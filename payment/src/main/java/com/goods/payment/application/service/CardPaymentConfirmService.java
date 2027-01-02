package com.goods.payment.application.service;

import com.goods.payment.application.dto.CardPaymentConfirmCommand;
import com.goods.payment.application.dto.CardPaymentConfirmResult;
import com.goods.payment.common.exception.OrderNotPayableException;
import com.goods.payment.common.exception.PaymentGatewayException;
import com.goods.payment.common.exception.PaymentGatewayRejectedException;
import com.goods.payment.domain.entity.CardTransaction;
import com.goods.payment.domain.entity.OrderPayment;
import com.goods.payment.domain.entity.OrderPaymentAllocation;
import com.goods.payment.domain.entity.PgPaymentRecord;
import com.goods.payment.domain.enumtype.CardTransactionStatus;
import com.goods.payment.domain.enumtype.OrderPaymentMethod;
import com.goods.payment.domain.model.CardFailureReason;
import com.goods.payment.domain.model.CardPaymentGroup;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.model.OrderEscrows;
import com.goods.payment.domain.model.TossPayment;
import com.goods.payment.domain.repository.CardTransactionRepository;
import com.goods.payment.domain.repository.EscrowRepository;
import com.goods.payment.domain.repository.OrderPaymentAllocationRepository;
import com.goods.payment.domain.repository.OrderPaymentRepository;
import com.goods.payment.domain.repository.PgPaymentRecordRepository;
import com.goods.payment.domain.service.CardConfirmResultEventPublisher;
import com.goods.payment.domain.service.IdGenerator;
import com.goods.payment.domain.service.OrderPaymentValidationData;
import com.goods.payment.domain.service.OrderPaymentValidationGateway;
import com.goods.payment.domain.service.TimeProvider;
import com.goods.payment.domain.service.TossPaymentCancellation;
import com.goods.payment.domain.service.TossPaymentConfirmation;
import com.goods.payment.domain.service.TossPaymentGateway;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
public class CardPaymentConfirmService {

    private static final String ORDER_NOT_PAYABLE_REASON = "결제할 수 없는 주문이라 승인된 결제를 취소했습니다.";

    private final CardTransactionRepository cardTransactionRepository;
    private final EscrowRepository escrowRepository;
    private final OrderPaymentRepository orderPaymentRepository;
    private final OrderPaymentAllocationRepository orderPaymentAllocationRepository;
    private final PgPaymentRecordRepository pgPaymentRecordRepository;
    private final TossPaymentGateway tossPaymentGateway;
    private final OrderPaymentValidationGateway orderPaymentValidationGateway;
    private final CardConfirmResultEventPublisher cardConfirmResultEventPublisher;
    private final IdGenerator idGenerator;
    private final TimeProvider timeProvider;
    private final TransactionTemplate transactionTemplate;

    public CardPaymentConfirmResult confirmCardPayment(CardPaymentConfirmCommand command) {
        List<CardTransaction> previousPayments = cardTransactionRepository.findPaymentsByPgOrderId(command.orderId().toString());
        Optional<CardPaymentGroup> approvedGroup = CardPaymentGroup.findApproved(previousPayments);
        if (approvedGroup.isPresent()) {
            return createRetryResult(command, approvedGroup.get());
        }

        OrderPaymentValidationData validationData = validateOrderPaymentOrPublishFailure(command);

        UUID groupId = transactionTemplate.execute(status -> savePendingPayment(command, validationData));
        TossPaymentConfirmation confirmation = confirmWithToss(command, groupId);

        return completePayment(command, groupId, validationData, confirmation);
    }

    public void recoverPendingPayment(UUID groupId) {
        CardPaymentGroup group = new CardPaymentGroup(cardTransactionRepository.findByTransactionGroupId(groupId));
        if (!group.isPending()) {
            return;
        }
        CardPaymentConfirmCommand command = CardPaymentConfirmCommand.restore(group);

        List<CardTransaction> orderPayments = cardTransactionRepository.findPaymentsByPgOrderId(command.orderId().toString());
        if (group.isSupersededBy(orderPayments)) {
            log.warn("같은 주문의 다른 카드 결제가 이미 승인되어 대기 결제를 실패 처리합니다. transactionGroupId={}", groupId);
            failPayment(groupId);
            return;
        }

        TossPayment tossPayment = tossPaymentGateway.findPayment(command.paymentKey());
        if (tossPayment.isCanceledPaymentOf(command.orderId().toString())) {
            finishCanceledPayment(command, groupId, tossPayment.approvedAt());
            return;
        }
        if (tossPayment.isUndetermined()) {
            log.warn("토스 결제 상태가 확정되지 않아 다음 주기에 다시 확인합니다. transactionGroupId={} status={}", groupId, tossPayment.status());
            return;
        }
        savePgRecord(PgPaymentRecord.create(
                idGenerator.generateUuid(),
                command.orderId().toString(),
                tossPayment,
                timeProvider.now()));

        if (tossPayment.isNeverApproved()) {
            log.warn("토스에서 승인되지 않은 결제라 실패 처리합니다. transactionGroupId={} status={}", groupId, tossPayment.status());
            failPayment(groupId, () -> cardConfirmResultEventPublisher.publishConfirmFailed(
                    command.orderId(),
                    "토스에서 승인되지 않은 결제입니다."));
            return;
        }

        TossPaymentConfirmation confirmation = tossPayment.createConfirmation();
        confirmation.validateCardPayment(command.orderId().toString(), new Money(command.amount()));
        OrderPaymentValidationData validationData;
        try {
            validationData = validateOrderPayment(command);
        } catch (OrderNotPayableException exception) {
            log.warn("결제할 수 없는 주문이라 승인된 카드 결제를 취소합니다. orderId={} transactionGroupId={}", command.orderId(), groupId, exception);
            cancelApprovedPayment(command, groupId, confirmation);
            return;
        }
        completePayment(command, groupId, validationData, confirmation);
    }

    private void cancelApprovedPayment(CardPaymentConfirmCommand command,
                                       UUID groupId,
                                       TossPaymentConfirmation confirmation)
    {
        TossPaymentCancellation cancellation = tossPaymentGateway.cancel(
                confirmation.paymentKey(),
                ORDER_NOT_PAYABLE_REASON,
                confirmation.approvedAmount(),
                groupId);
        savePgRecord(PgPaymentRecord.create(
                idGenerator.generateUuid(),
                command.orderId().toString(),
                cancellation,
                timeProvider.now()));
        finishCanceledPayment(command, groupId, confirmation.approvedAt());
    }

    private void finishCanceledPayment(CardPaymentConfirmCommand command,
                                       UUID groupId,
                                       LocalDateTime approvedAt)
    {
        failPayment(groupId, () -> cardConfirmResultEventPublisher.publishApprovalCanceled(
                command.orderId(),
                approvedAt,
                ORDER_NOT_PAYABLE_REASON));
    }

    private OrderPaymentValidationData validateOrderPaymentOrPublishFailure(CardPaymentConfirmCommand command) {
        try {
            return validateOrderPayment(command);
        } catch (RuntimeException exception) {
            publishRequestFailed(command, exception);
            throw exception;
        }
    }

    private void publishRequestFailed(CardPaymentConfirmCommand command, RuntimeException exception) {
        cardConfirmResultEventPublisher.publishConfirmFailed(command.orderId(), resolveFailureReason(exception));
    }

    private CardPaymentConfirmResult createRetryResult(CardPaymentConfirmCommand command, CardPaymentGroup approvedGroup) {
        approvedGroup.validateRetryOf(command.buyerId(), new Money(command.amount()));
        return new CardPaymentConfirmResult(
                approvedGroup.findGroupId(),
                command.orderId(),
                command.buyerId(),
                approvedGroup.findApprovedAmount().amount(),
                CardTransactionStatus.SUCCESS,
                approvedGroup.findApprovedAt());
    }

    private UUID savePendingPayment(CardPaymentConfirmCommand command, OrderPaymentValidationData validationData) {
        List<CardTransaction> previousPayments = cardTransactionRepository.findPaymentsByPgOrderId(command.orderId().toString());
        CardPaymentGroup group = CardPaymentGroup.create(
                idGenerator,
                previousPayments,
                command.buyerId(),
                command.orderId(),
                command.paymentKey(),
                validationData.orderItems(),
                timeProvider.now());
        cardTransactionRepository.saveAll(group.findTransactions());
        return group.findGroupId();
    }

    private TossPaymentConfirmation confirmWithToss(CardPaymentConfirmCommand command, UUID groupId) {
        TossPaymentConfirmation confirmation;
        try {
            confirmation = tossPaymentGateway.confirm(
                    command.paymentKey(),
                    command.orderId().toString(),
                    command.amount());
        } catch (PaymentGatewayRejectedException exception) {
            saveRejectionRecord(command, exception);
            failPayment(groupId, () -> cardConfirmResultEventPublisher.publishConfirmFailed(
                    command.orderId(),
                    resolveFailureReason(exception)));
            throw exception;
        } catch (PaymentGatewayException exception) {
            saveRejectionRecord(command, exception);
            log.error("토스 승인 결과를 알 수 없어 카드 결제를 대기 상태로 남깁니다. orderId={}", command.orderId(), exception);
            throw exception;
        } catch (RuntimeException exception) {
            log.error("토스 승인 결과를 알 수 없어 카드 결제를 대기 상태로 남깁니다. orderId={}", command.orderId(), exception);
            throw exception;
        }
        savePgRecord(PgPaymentRecord.create(idGenerator.generateUuid(), confirmation, timeProvider.now()));
        return confirmation;
    }

    private void saveRejectionRecord(CardPaymentConfirmCommand command, PaymentGatewayException exception) {
        PgPaymentRecord.createIfResponded(
                        idGenerator.generateUuid(),
                        command.paymentKey(),
                        command.orderId().toString(),
                        exception,
                        timeProvider.now())
                .ifPresent(this::savePgRecord);
    }

    private void savePgRecord(PgPaymentRecord record) {
        try {
            transactionTemplate.executeWithoutResult(status -> pgPaymentRecordRepository.save(record));
        } catch (RuntimeException exception) {
            log.error("PG 응답 기록 저장에 실패했습니다. paymentKey={}", record.getPaymentKey(), exception);
        }
    }

    private void failPayment(UUID groupId) {
        transactionTemplate.executeWithoutResult(status -> {
            CardPaymentGroup group = new CardPaymentGroup(cardTransactionRepository.findByTransactionGroupId(groupId));
            group.fail();
            cardTransactionRepository.saveAll(group.findTransactions());
        });
    }

    private void failPayment(UUID groupId, Runnable publishResult) {
        transactionTemplate.executeWithoutResult(status -> {
            failPayment(groupId);
            publishResult.run();
        });
    }

    private CardPaymentConfirmResult completePayment(
            CardPaymentConfirmCommand command,
            UUID groupId,
            OrderPaymentValidationData validationData,
            TossPaymentConfirmation confirmation) {
        try {
            confirmation.validateCardPayment(command.orderId().toString(), new Money(command.amount()));
            return transactionTemplate.execute(status -> approvePayment(command, groupId, validationData, confirmation));
        } catch (RuntimeException exception) {
            log.error("토스 승인 뒤 결제 반영에 실패해 카드 결제를 대기 상태로 남깁니다. orderId={}", command.orderId(), exception);
            throw exception;
        }
    }

    private CardPaymentConfirmResult approvePayment(
            CardPaymentConfirmCommand command,
            UUID groupId,
            OrderPaymentValidationData validationData,
            TossPaymentConfirmation confirmation) {
        CardPaymentGroup group = new CardPaymentGroup(cardTransactionRepository.findByTransactionGroupId(groupId));
        group.approve(confirmation);
        cardTransactionRepository.saveAll(group.findTransactions());

        OrderEscrows heldEscrows = OrderEscrows.hold(
                command.orderId(),
                validationData.orderItems(),
                idGenerator,
                confirmation.approvedAt());
        escrowRepository.saveAll(heldEscrows.findEscrows());
        saveOrderPaymentRecords(command, group, confirmation.approvedAt());
        cardConfirmResultEventPublisher.publishConfirmSucceeded(command.orderId(), confirmation.approvedAt());

        return new CardPaymentConfirmResult(
                groupId,
                command.orderId(),
                command.buyerId(),
                confirmation.approvedAmount(),
                CardTransactionStatus.SUCCESS,
                confirmation.approvedAt());
    }

    private OrderPaymentValidationData validateOrderPayment(CardPaymentConfirmCommand command) {
        OrderPaymentValidationData validationData = orderPaymentValidationGateway.validate(
                command.orderId(), command.buyerId(), command.amount());
        validationData.validatePayableAmount(new Money(command.amount()));
        return validationData;
    }

    private String resolveFailureReason(Exception exception) {
        return new CardFailureReason(exception.getMessage()).value();
    }

    private void saveOrderPaymentRecords(
            CardPaymentConfirmCommand command,
            CardPaymentGroup group,
            LocalDateTime paidAt) {
        Money paidAmount = group.findApprovedAmount();
        OrderPayment orderPayment = OrderPayment.createSucceeded(
                idGenerator.generateUuid(),
                command.orderId(),
                command.buyerId(),
                paidAmount,
                OrderPaymentMethod.CARD,
                paidAt);
        OrderPayment savedOrderPayment = orderPaymentRepository.save(orderPayment);

        OrderPaymentAllocation cardAllocation = OrderPaymentAllocation.cardAllocation(
                idGenerator.generateUuid(),
                savedOrderPayment.getId(),
                paidAmount,
                group.findGroupId(),
                paidAt);
        orderPaymentAllocationRepository.saveAll(List.of(cardAllocation));
    }
}
