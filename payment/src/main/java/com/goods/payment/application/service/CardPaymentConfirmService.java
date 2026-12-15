package com.goods.payment.application.service;

import com.goods.payment.application.dto.CardPaymentConfirmCommand;
import com.goods.payment.application.dto.CardPaymentConfirmResult;
import com.goods.payment.application.dto.OrderPaymentValidationCommand;
import com.goods.payment.common.exception.InvalidCardPaymentRequestException;
import com.goods.payment.common.exception.PaymentGatewayException;
import com.goods.payment.common.exception.PaymentGatewayRejectedException;
import com.goods.payment.domain.entity.CardTransaction;
import com.goods.payment.domain.entity.OrderPayment;
import com.goods.payment.domain.entity.OrderPaymentAllocation;
import com.goods.payment.domain.entity.PgPaymentRecord;
import com.goods.payment.domain.enumtype.CardTransactionStatus;
import com.goods.payment.domain.enumtype.OrderPaymentMethod;
import com.goods.payment.domain.model.CardPaymentGroup;
import com.goods.payment.domain.model.OrderEscrows;
import com.goods.payment.domain.model.TossPayment;
import com.goods.payment.domain.repository.CardTransactionRepository;
import com.goods.payment.domain.repository.EscrowRepository;
import com.goods.payment.domain.repository.OrderPaymentAllocationRepository;
import com.goods.payment.domain.repository.OrderPaymentRepository;
import com.goods.payment.domain.repository.PgPaymentRecordRepository;
import com.goods.payment.domain.service.CardConfirmResultEventPublisher;
import com.goods.payment.domain.service.IdentifierGenerator;
import com.goods.payment.domain.service.OrderPaymentValidationData;
import com.goods.payment.domain.service.OrderPaymentValidationItemData;
import com.goods.payment.domain.service.TimeProvider;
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

    private static final String DEFAULT_FAILURE_REASON = "카드 결제 승인 처리에 실패했습니다.";

    private final CardTransactionRepository cardTransactionRepository;
    private final EscrowRepository escrowRepository;
    private final OrderPaymentRepository orderPaymentRepository;
    private final OrderPaymentAllocationRepository orderPaymentAllocationRepository;
    private final PgPaymentRecordRepository pgPaymentRecordRepository;
    private final TossPaymentGateway tossPaymentGateway;
    private final OrderPaymentValidationService orderPaymentValidationService;
    private final CardConfirmResultEventPublisher cardConfirmResultEventPublisher;
    private final IdentifierGenerator identifierGenerator;
    private final TimeProvider timeProvider;
    private final TransactionTemplate transactionTemplate;

    public CardPaymentConfirmResult confirmCardPayment(CardPaymentConfirmCommand command) {
        validateCommandOrPublishFailure(command);

        List<CardTransaction> previousPayments = cardTransactionRepository.findPaymentsByPgOrderId(command.orderId().toString());
        Optional<CardPaymentGroup> approvedGroup = CardPaymentGroup.findApproved(previousPayments);
        if (approvedGroup.isPresent()) {
            return createRetryResult(command, approvedGroup.get());
        }

        OrderPaymentValidationData validationData = validateOrderPaymentOrPublishFailure(command);

        UUID groupId = transactionTemplate.execute(status -> savePendingPayment(command, validationData));
        TossPaymentConfirmation confirmation = confirmWithToss(command, groupId);

        CardPaymentConfirmResult result = completePayment(command, groupId, validationData, confirmation);
        cardConfirmResultEventPublisher.publishConfirmSucceeded(command.orderId());
        return result;
    }

    public void recoverPendingPayment(UUID groupId) {
        CardPaymentGroup group = new CardPaymentGroup(cardTransactionRepository.findByTransactionGroupId(groupId));
        if (!group.isPending()) {
            return;
        }
        CardPaymentConfirmCommand command = new CardPaymentConfirmCommand(
                group.findBuyerId(),
                group.findOrderId(),
                group.findPaymentKey(),
                group.findRequestedAmount());

        List<CardTransaction> orderPayments = cardTransactionRepository.findPaymentsByPgOrderId(command.orderId().toString());
        if (CardPaymentGroup.findApproved(orderPayments).isPresent()) {
            log.warn("같은 주문의 다른 카드 결제가 이미 승인되어 대기 결제를 실패 처리합니다. transactionGroupId={}", groupId);
            failPayment(groupId);
            return;
        }

        TossPayment tossPayment = tossPaymentGateway.findPayment(command.paymentKey());
        if (!tossPayment.isApproved() && !tossPayment.isNeverApproved()) {
            log.warn("토스 결제 상태가 확정되지 않아 다음 주기에 다시 확인합니다. transactionGroupId={} status={}", groupId, tossPayment.status());
            return;
        }
        savePgRecord(PgPaymentRecord.create(
                identifierGenerator.generateUuid(),
                command.orderId().toString(),
                tossPayment,
                timeProvider.now()));

        if (tossPayment.isNeverApproved()) {
            log.warn("토스에서 승인되지 않은 결제라 실패 처리합니다. transactionGroupId={} status={}", groupId, tossPayment.status());
            failPayment(groupId);
            cardConfirmResultEventPublisher.publishConfirmFailed(command.orderId(), "토스에서 승인되지 않은 결제입니다.");
            return;
        }

        TossPaymentConfirmation confirmation = tossPayment.createConfirmation();
        OrderPaymentValidationData validationData = validateOrderPayment(command);
        completePayment(command, groupId, validationData, confirmation);
        cardConfirmResultEventPublisher.publishConfirmSucceeded(command.orderId());
    }

    private void validateCommandOrPublishFailure(CardPaymentConfirmCommand command) {
        try {
            validateCommand(command);
        } catch (RuntimeException exception) {
            publishRequestFailed(command, exception);
            throw exception;
        }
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
        if (command != null && command.orderId() != null) {
            cardConfirmResultEventPublisher.publishConfirmFailed(command.orderId(), resolveFailureReason(exception));
        }
    }

    private CardPaymentConfirmResult createRetryResult(CardPaymentConfirmCommand command, CardPaymentGroup approvedGroup) {
        approvedGroup.validateRetryOf(command.buyerId(), command.amount());
        return new CardPaymentConfirmResult(
                approvedGroup.findGroupId(),
                command.orderId(),
                command.buyerId(),
                approvedGroup.findApprovedAmount(),
                CardTransactionStatus.SUCCESS,
                approvedGroup.findApprovedAt());
    }

    private UUID savePendingPayment(CardPaymentConfirmCommand command, OrderPaymentValidationData validationData) {
        List<CardTransaction> previousPayments = cardTransactionRepository.findPaymentsByPgOrderId(command.orderId().toString());
        CardPaymentGroup group = CardPaymentGroup.create(
                identifierGenerator,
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
            failPayment(groupId);
            cardConfirmResultEventPublisher.publishConfirmFailed(command.orderId(), resolveFailureReason(exception));
            throw exception;
        } catch (PaymentGatewayException exception) {
            saveRejectionRecord(command, exception);
            log.error("토스 승인 결과를 알 수 없어 카드 결제를 대기 상태로 남깁니다. orderId={}", command.orderId(), exception);
            throw exception;
        } catch (RuntimeException exception) {
            log.error("토스 승인 결과를 알 수 없어 카드 결제를 대기 상태로 남깁니다. orderId={}", command.orderId(), exception);
            throw exception;
        }
        savePgRecord(PgPaymentRecord.create(identifierGenerator.generateUuid(), confirmation, timeProvider.now()));
        return confirmation;
    }

    private void saveRejectionRecord(CardPaymentConfirmCommand command, PaymentGatewayException exception) {
        if (!exception.hasResponse()) {
            return;
        }
        savePgRecord(PgPaymentRecord.create(
                identifierGenerator.generateUuid(),
                command.paymentKey(),
                command.orderId().toString(),
                exception,
                timeProvider.now()));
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

    private CardPaymentConfirmResult completePayment(
            CardPaymentConfirmCommand command,
            UUID groupId,
            OrderPaymentValidationData validationData,
            TossPaymentConfirmation confirmation) {
        try {
            confirmation.validateCardPayment(command.orderId().toString(), command.amount());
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
                identifierGenerator,
                confirmation.approvedAt());
        escrowRepository.saveAll(heldEscrows.findEscrows());
        saveOrderPaymentRecords(command, groupId, confirmation.approvedAt());

        return new CardPaymentConfirmResult(
                groupId,
                command.orderId(),
                command.buyerId(),
                confirmation.approvedAmount(),
                CardTransactionStatus.SUCCESS,
                confirmation.approvedAt());
    }

    private void validateCommand(CardPaymentConfirmCommand command) {
        if (command == null) {
            throw new InvalidCardPaymentRequestException("카드 결제 승인 요청이 필요합니다.");
        }
        if (command.buyerId() == null) {
            throw new InvalidCardPaymentRequestException("구매자 ID는 필수입니다.");
        }
        if (command.orderId() == null) {
            throw new InvalidCardPaymentRequestException("주문 ID는 필수입니다.");
        }
        if (command.paymentKey() == null || command.paymentKey().isBlank()) {
            throw new InvalidCardPaymentRequestException("paymentKey는 필수입니다.");
        }
        if (command.amount() <= 0) {
            throw new InvalidCardPaymentRequestException("결제 금액은 0보다 커야 합니다.");
        }
    }

    private OrderPaymentValidationData validateOrderPayment(CardPaymentConfirmCommand command) {
        OrderPaymentValidationData validationData = orderPaymentValidationService.validateOrderPayment(
                new OrderPaymentValidationCommand(command.orderId(), command.buyerId(), java.math.BigDecimal.valueOf(command.amount())));
        if (validationData == null || validationData.orderItems() == null || validationData.orderItems().isEmpty()) {
            throw new InvalidCardPaymentRequestException("주문 결제 검증 결과에 주문 항목이 없습니다.");
        }

        java.math.BigDecimal orderItemsTotalAmount = getOrderItemsTotalAmount(validationData);

        if (orderItemsTotalAmount.compareTo(java.math.BigDecimal.valueOf(command.amount())) != 0) {
            throw new InvalidCardPaymentRequestException("주문 항목 합계와 요청 결제 금액이 일치하지 않습니다.");
        }
        return validationData;
    }

    private static java.math.BigDecimal getOrderItemsTotalAmount(OrderPaymentValidationData validationData) {
        java.math.BigDecimal orderItemsTotalAmount = java.math.BigDecimal.ZERO;
        for (OrderPaymentValidationItemData orderItem : validationData.orderItems()) {
            if (orderItem == null) {
                throw new InvalidCardPaymentRequestException("주문 결제 검증 결과에 비어 있는 주문 항목이 포함되어 있습니다.");
            }
            if (orderItem.orderItemId() == null) {
                throw new InvalidCardPaymentRequestException("주문 결제 검증 결과에 주문 항목 ID가 없습니다.");
            }
            if (orderItem.sellerId() == null) {
                throw new InvalidCardPaymentRequestException("주문 결제 검증 결과에 판매자 ID가 없습니다.");
            }
            if (orderItem.lineAmount() == null || orderItem.lineAmount().compareTo(java.math.BigDecimal.ZERO) <= 0) {
                throw new InvalidCardPaymentRequestException("주문 결제 검증 결과의 주문 항목 금액이 올바르지 않습니다.");
            }
            orderItemsTotalAmount = orderItemsTotalAmount.add(orderItem.lineAmount());
        }
        return orderItemsTotalAmount;
    }

    private String resolveFailureReason(Exception exception) {
        return resolveFailureReason(exception.getMessage());
    }

    private String resolveFailureReason(String failureReason) {
        if (failureReason == null || failureReason.isBlank()) {
            return DEFAULT_FAILURE_REASON;
        }
        return failureReason;
    }

    private void saveOrderPaymentRecords(
            CardPaymentConfirmCommand command,
            UUID cardTransactionGroupId,
            LocalDateTime paidAt) {
        OrderPayment orderPayment = OrderPayment.createSucceeded(
                identifierGenerator.generateUuid(),
                command.orderId(),
                command.buyerId(),
                java.math.BigDecimal.valueOf(command.amount()),
                OrderPaymentMethod.CARD,
                paidAt);
        OrderPayment savedOrderPayment = orderPaymentRepository.save(orderPayment);

        OrderPaymentAllocation cardAllocation = OrderPaymentAllocation.cardAllocation(
                identifierGenerator.generateUuid(),
                savedOrderPayment.getOrderPaymentId(),
                java.math.BigDecimal.valueOf(command.amount()),
                cardTransactionGroupId,
                paidAt);
        orderPaymentAllocationRepository.saveAll(List.of(cardAllocation));
    }
}
