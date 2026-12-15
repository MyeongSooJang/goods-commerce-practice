package com.goods.payment.application.service;

import com.goods.payment.application.dto.PaymentRefundCommand;
import com.goods.payment.application.dto.PaymentRefundItemCommand;
import com.goods.payment.application.dto.PaymentRefundItemResult;
import com.goods.payment.application.dto.PaymentRefundResult;
import com.goods.payment.application.dto.RefundNextAction;
import com.goods.payment.application.dto.RefundStepResult;
import com.goods.payment.application.dto.SellerRefundCommand;
import com.goods.payment.common.exception.InvalidOrderPaymentRequestException;
import com.goods.payment.common.exception.PaymentGatewayRejectedException;
import com.goods.payment.common.exception.RefundInProgressException;
import com.goods.payment.common.exception.WalletNotFoundException;
import com.goods.payment.domain.entity.CardTransaction;
import com.goods.payment.domain.entity.Escrow;
import com.goods.payment.domain.entity.OrderPayment;
import com.goods.payment.domain.entity.PaymentRefund;
import com.goods.payment.domain.entity.PaymentRefundAllocation;
import com.goods.payment.domain.entity.PaymentRefundItem;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletTransaction;
import com.goods.payment.domain.enumtype.CardTransactionCancelScope;
import com.goods.payment.domain.enumtype.PaymentRefundMethod;
import com.goods.payment.domain.enumtype.PaymentRefundStatus;
import com.goods.payment.domain.enumtype.PaymentRefundType;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.model.OrderEscrows;
import com.goods.payment.domain.model.TossPayment;
import com.goods.payment.domain.repository.CardTransactionRepository;
import com.goods.payment.domain.repository.EscrowRepository;
import com.goods.payment.domain.repository.OrderPaymentRepository;
import com.goods.payment.domain.repository.PaymentRefundAllocationRepository;
import com.goods.payment.domain.repository.PaymentRefundItemRepository;
import com.goods.payment.domain.repository.PaymentRefundRepository;
import com.goods.payment.domain.repository.WalletRepository;
import com.goods.payment.domain.repository.WalletTransactionRepository;
import com.goods.payment.domain.service.IdentifierGenerator;
import com.goods.payment.domain.service.OrderRefundNotificationGateway;
import com.goods.payment.domain.service.TimeProvider;
import com.goods.payment.domain.service.TossPaymentGateway;
import com.goods.payment.application.port.PaymentEventPort;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentRefundService {

    private final PaymentRefundRepository paymentRefundRepository;
    private final PaymentRefundAllocationRepository paymentRefundAllocationRepository;
    private final PaymentRefundItemRepository paymentRefundItemRepository;
    private final WalletRepository walletRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final CardTransactionRepository cardTransactionRepository;
    private final EscrowRepository escrowRepository;
    private final TossPaymentGateway tossPaymentGateway;
    private final IdentifierGenerator identifierGenerator;
    private final TimeProvider timeProvider;
    private final OrderPaymentRepository orderPaymentRepository;
    private final OrderRefundNotificationGateway orderRefundNotificationGateway;
    private final PaymentEventPort paymentEventPort;
    private final TransactionTemplate transactionTemplate;

    public PaymentRefundResult requestCancellation(PaymentRefundCommand command) {
        return processCancellation(command, CompletionFlow.CANCELLATION_API);
    }

    public PaymentRefundResult requestSellerRefund(SellerRefundCommand command) {
        PaymentRefundCommand sellerRefundCommand = transactionTemplate.execute(
                status -> buildSellerRefundCommandFromEscrow(command)
        );
        return processCancellation(sellerRefundCommand, CompletionFlow.SELLER_REFUND_KAFKA);
    }

    private PaymentRefundResult processCancellation(
            PaymentRefundCommand command,
            CompletionFlow completionFlow
    ) {
        validateRefundCommand(command);

        RefundStepResult started = transactionTemplate.execute(status -> startRefund(command, completionFlow));
        if (started.nextAction() == RefundNextAction.CANCEL_CARD) {
            return cancelCardAndCompleteRefund(started.result().refundId(), completionFlow);
        }
        return finishAfterCommit(started, command.items());
    }

    public PaymentRefundResult recoverProcessingRefund(UUID refundId) {
        PaymentRefund refund = findRefund(refundId);
        if (!refund.isProcessing()) {
            return findRefundResult(refundId);
        }

        List<PaymentRefundItemCommand> itemCommands = createRefundItemCommands(
                paymentRefundItemRepository.findAllByRefundId(refundId)
        );
        List<CardTransaction> orderCardPayments = findOrderCardPayments(refund.getOrderId());
        Map<UUID, CardTransaction> originalPaymentMap = mapOriginalPaymentsByOrderItemId(orderCardPayments);
        long cardRefundAmount = calculateTotalRefundAmount(findCardRefundItems(itemCommands, originalPaymentMap));

        TossPayment tossPayment = tossPaymentGateway.findPayment(resolveCardPaymentKey(orderCardPayments));
        long unrecordedCanceledAmount = tossPayment.findCanceledAmount() - sumRecordedCancelAmount(orderCardPayments);
        if (cardRefundAmount > 0 && unrecordedCanceledAmount >= cardRefundAmount) {
            RefundStepResult completed = transactionTemplate.execute(status -> completeCardRefund(
                    refundId,
                    cardRefundAmount,
                    tossPayment.findLastCanceledAt(),
                    CompletionFlow.RECOVERY
            ));
            return completed.result();
        }
        return transactionTemplate.execute(
                status -> failProcessingRefund(refundId, "Toss에서 카드 취소가 확인되지 않았습니다.")
        );
    }

    private List<CardTransaction> findOrderCardPayments(UUID orderId) {
        List<UUID> orderItemIds = escrowRepository.findAllByOrderId(orderId).stream()
                .map(Escrow::getOrderItemId)
                .toList();
        return cardTransactionRepository.findSuccessfulPaymentsByOrderItemIds(orderItemIds);
    }

    private long sumRecordedCancelAmount(List<CardTransaction> originalPayments) {
        List<UUID> originalTransactionIds = originalPayments.stream()
                .map(CardTransaction::getCardTransactionId)
                .toList();
        return cardTransactionRepository.findSuccessfulCancelsByRelatedTransactionIds(originalTransactionIds).stream()
                .mapToLong(this::resolveApprovedAmount)
                .sum();
    }

    private PaymentRefundResult cancelCardAndCompleteRefund(UUID refundId, CompletionFlow completionFlow) {
        PaymentRefund refund = findRefund(refundId);
        List<PaymentRefundItemCommand> itemCommands = createRefundItemCommands(
                paymentRefundItemRepository.findAllByRefundId(refundId)
        );

        TossPaymentGateway.TossPaymentCancellation cancellation;
        try {
            cancellation = cancelCardPayment(refund, itemCommands);
        } catch (PaymentGatewayRejectedException exception) {
            return transactionTemplate.execute(status -> failProcessingRefund(refundId, exception.getMessage()));
        } catch (RuntimeException exception) {
            log.error("카드 취소 결과를 알 수 없어 환불을 처리 중으로 남깁니다. refundId={}", refundId, exception);
            return findRefundResult(refundId);
        }

        RefundStepResult completed;
        try {
            completed = transactionTemplate.execute(status -> completeCardRefund(
                    refundId,
                    cancellation.canceledAmount(),
                    cancellation.canceledAt(),
                    completionFlow
            ));
        } catch (RuntimeException exception) {
            log.error("카드 취소 후 환불 완료 처리에 실패해 처리 중으로 남깁니다. refundId={}", refundId, exception);
            return findRefundResult(refundId);
        }
        return finishAfterCommit(completed, itemCommands);
    }

    private RefundStepResult startRefund(PaymentRefundCommand command, CompletionFlow completionFlow) {
        PaymentRefund existingRefund = findExistingRefundByRequestId(command.orderCancelRequestId());
        if (existingRefund != null) {
            return createExistingRefundStep(existingRefund);
        }

        escrowRepository.lockAllByOrderId(command.orderId());

        existingRefund = findExistingRefundByRequestId(command.orderCancelRequestId());
        if (existingRefund != null) {
            return createExistingRefundStep(existingRefund);
        }

        LocalDateTime requestedAt = timeProvider.now();
        long totalRefundAmount = calculateTotalRefundAmount(command.items());
        PaymentRefundMethod paymentMethod = resolvePaymentRefundMethod(command.items());
        validateCardRefundReason(paymentMethod, command.reason(), totalRefundAmount);

        if (totalRefundAmount == 0) {
            PaymentRefund refund = saveProcessingRefund(command, paymentMethod, totalRefundAmount, requestedAt);
            List<PaymentRefundItem> items = saveRefundItems(refund, command.items(), requestedAt);
            return succeedRefund(refund, items, command.items(), completionFlow);
        }

        Map<UUID, Money> refundAmountByOrderItemId = createRefundAmountByOrderItemId(command.items());
        boolean cardCancellationRequired = paymentMethod != PaymentRefundMethod.WALLET;
        OrderEscrows orderEscrows;
        try {
            orderEscrows = findRefundableEscrows(command.orderId(), command.buyerMemberId(), refundAmountByOrderItemId);
            if (cardCancellationRequired) {
                validateCardCancellable(command.items(), command.buyerMemberId());
            }
        } catch (RefundInProgressException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            return saveFailedRefund(command, paymentMethod, totalRefundAmount, requestedAt, exception.getMessage());
        }

        PaymentRefund refund = saveProcessingRefund(command, paymentMethod, totalRefundAmount, requestedAt);
        List<PaymentRefundItem> items = saveRefundItems(refund, command.items(), requestedAt);

        if (cardCancellationRequired) {
            escrowRepository.saveAll(orderEscrows.startRefund(command.orderId(), refundAmountByOrderItemId));
            return new RefundStepResult(createPaymentRefundResult(refund, items), RefundNextAction.CANCEL_CARD);
        }

        LocalDateTime refundedAt = timeProvider.now();
        PaymentRefundAllocation walletAllocation = executeWalletRefund(refund, totalRefundAmount, refundedAt);
        paymentRefundAllocationRepository.saveAll(List.of(walletAllocation));
        refundEscrows(orderEscrows, command.orderId(), refundAmountByOrderItemId, refundedAt);
        return succeedRefund(refund, items, command.items(), completionFlow);
    }

    private RefundStepResult completeCardRefund(
            UUID refundId,
            long canceledAmount,
            LocalDateTime canceledAt,
            CompletionFlow completionFlow
    ) {
        PaymentRefund refund = findRefund(refundId);
        escrowRepository.lockAllByOrderId(refund.getOrderId());

        List<PaymentRefundItem> items = paymentRefundItemRepository.findAllByRefundId(refundId);
        if (!refund.isProcessing()) {
            return new RefundStepResult(createPaymentRefundResult(refund, items), RefundNextAction.NONE);
        }

        List<PaymentRefundItemCommand> itemCommands = createRefundItemCommands(items);
        Map<UUID, Money> refundAmountByOrderItemId = createRefundAmountByOrderItemId(itemCommands);
        OrderEscrows orderEscrows = new OrderEscrows(
                escrowRepository.findAllByOrderItemIdIn(List.copyOf(refundAmountByOrderItemId.keySet()))
        );

        LocalDateTime refundedAt = timeProvider.now();
        List<PaymentRefundAllocation> allocations = recordCardRefund(
                refund,
                itemCommands,
                canceledAmount,
                canceledAt,
                refundedAt
        );
        paymentRefundAllocationRepository.saveAll(allocations);
        refundEscrows(orderEscrows, refund.getOrderId(), refundAmountByOrderItemId, refundedAt);
        return succeedRefund(refund, items, itemCommands, completionFlow);
    }

    private PaymentRefundResult failProcessingRefund(UUID refundId, String failureReason) {
        PaymentRefund refund = findRefund(refundId);
        escrowRepository.lockAllByOrderId(refund.getOrderId());

        List<PaymentRefundItem> items = paymentRefundItemRepository.findAllByRefundId(refundId);
        if (!refund.isProcessing()) {
            return createPaymentRefundResult(refund, items);
        }

        List<UUID> orderItemIds = items.stream().map(PaymentRefundItem::getOrderItemId).toList();
        OrderEscrows orderEscrows = new OrderEscrows(escrowRepository.findAllByOrderItemIdIn(orderItemIds));
        escrowRepository.saveAll(orderEscrows.cancelRefund());

        LocalDateTime failedAt = timeProvider.now();
        markAllRefundItemsFailed(items, resolveFailureReason(failureReason), failedAt);
        List<PaymentRefundItem> failedItems = paymentRefundItemRepository.saveAll(items);
        refund.markFailed(failedAt, failedAt);
        PaymentRefund failedRefund = paymentRefundRepository.save(refund);
        return createPaymentRefundResult(failedRefund, failedItems);
    }

    private RefundStepResult succeedRefund(
            PaymentRefund refund,
            List<PaymentRefundItem> items,
            List<PaymentRefundItemCommand> itemCommands,
            CompletionFlow completionFlow
    ) {
        LocalDateTime succeededAt = timeProvider.now();
        markAllRefundItemsSucceeded(items, succeededAt);
        List<PaymentRefundItem> succeededItems = paymentRefundItemRepository.saveAll(items);

        refund.markSucceeded(succeededAt, succeededAt);
        PaymentRefund succeededRefund = paymentRefundRepository.save(refund);

        updateOrderPaymentStatusAfterRefundSucceeded(succeededRefund.getOrderId());
        RefundNextAction nextAction = announceCompletion(succeededRefund, itemCommands, completionFlow);
        return new RefundStepResult(createPaymentRefundResult(succeededRefund, succeededItems), nextAction);
    }

    private RefundStepResult saveFailedRefund(
            PaymentRefundCommand command,
            PaymentRefundMethod paymentMethod,
            long totalRefundAmount,
            LocalDateTime failedAt,
            String failureReason
    ) {
        PaymentRefund failedRefund = paymentRefundRepository.save(PaymentRefund.createFailed(
                identifierGenerator.generateUuid(),
                command.orderCancelRequestId(),
                command.orderId(),
                command.buyerMemberId(),
                command.refundType(),
                paymentMethod,
                totalRefundAmount,
                command.reason(),
                failedAt
        ));
        List<PaymentRefundItem> items = createRequestedRefundItems(failedRefund.getRefundId(), command.items(), failedAt);
        markAllRefundItemsFailed(items, resolveFailureReason(failureReason), failedAt);
        List<PaymentRefundItem> failedItems = paymentRefundItemRepository.saveAll(items);
        return new RefundStepResult(createPaymentRefundResult(failedRefund, failedItems), RefundNextAction.NONE);
    }

    private RefundStepResult createExistingRefundStep(PaymentRefund existingRefund) {
        List<PaymentRefundItem> items = paymentRefundItemRepository.findAllByRefundId(existingRefund.getRefundId());
        return new RefundStepResult(createPaymentRefundResult(existingRefund, items), RefundNextAction.NONE);
    }

    private PaymentRefundResult finishAfterCommit(RefundStepResult step, List<PaymentRefundItemCommand> itemCommands) {
        if (step.nextAction() == RefundNextAction.NOTIFY_ORDER_SERVICE) {
            notifyOrderCancellationCompletedByApi(step.result().orderId(), itemCommands);
        }
        return step.result();
    }

    private PaymentRefundResult findRefundResult(UUID refundId) {
        PaymentRefund refund = findRefund(refundId);
        return createPaymentRefundResult(refund, paymentRefundItemRepository.findAllByRefundId(refundId));
    }

    private PaymentRefund findRefund(UUID refundId) {
        return paymentRefundRepository.findByRefundId(refundId)
                .orElseThrow(() -> new InvalidOrderPaymentRequestException("환불을 찾을 수 없습니다. refundId=" + refundId));
    }

    private List<PaymentRefundItemCommand> createRefundItemCommands(List<PaymentRefundItem> items) {
        return items.stream()
                .map(item -> new PaymentRefundItemCommand(item.getOrderItemId(), item.getRefundAmount()))
                .toList();
    }

    private List<PaymentRefundItem> saveRefundItems(
            PaymentRefund refund,
            List<PaymentRefundItemCommand> itemCommands,
            LocalDateTime requestedAt
    ) {
        return paymentRefundItemRepository.saveAll(
                createRequestedRefundItems(refund.getRefundId(), itemCommands, requestedAt)
        );
    }

    private PaymentRefundCommand buildSellerRefundCommandFromEscrow(SellerRefundCommand command) {
        validateSellerRefundCommand(command);

        OrderEscrows orderEscrows = new OrderEscrows(escrowRepository.findAllByOrderItemIdIn(command.orderItemIds()));
        Map<UUID, Money> refundAmountByOrderItemId = orderEscrows.findSellerRefundAmounts(
                command.orderId(),
                command.sellerMemberId(),
                command.orderItemIds()
        );

        List<PaymentRefundItemCommand> refundItems = new ArrayList<>();
        for (Map.Entry<UUID, Money> refundEntry : refundAmountByOrderItemId.entrySet()) {
            refundItems.add(new PaymentRefundItemCommand(refundEntry.getKey(), refundEntry.getValue().amount()));
        }

        return new PaymentRefundCommand(
                command.orderId(),
                findOrderPayment(command.orderId()).getBuyerMemberId(),
                command.orderCancelRequestId(),
                command.refundType(),
                command.reason(),
                refundItems
        );
    }

    private void validateSellerRefundCommand(SellerRefundCommand command) {
        if (command == null) {
            throw new InvalidOrderPaymentRequestException("판매자 환불 요청은 필수입니다.");
        }
        if (command.orderId() == null) {
            throw new InvalidOrderPaymentRequestException("주문 ID는 필수입니다.");
        }
        if (command.sellerMemberId() == null) {
            throw new InvalidOrderPaymentRequestException("판매자 회원 ID는 필수입니다.");
        }
        if (command.orderCancelRequestId() == null) {
            throw new InvalidOrderPaymentRequestException("주문 취소 요청 ID는 필수입니다.");
        }
        if (command.refundType() == null) {
            throw new InvalidOrderPaymentRequestException("환불 유형은 필수입니다.");
        }
        if (command.orderItemIds() == null || command.orderItemIds().isEmpty()) {
            throw new InvalidOrderPaymentRequestException("주문 항목 ID 목록은 비어 있을 수 없습니다.");
        }

        Set<UUID> seenOrderItemIds = new HashSet<>();
        for (UUID orderItemId : command.orderItemIds()) {
            if (orderItemId == null) {
                throw new InvalidOrderPaymentRequestException("주문 항목 ID는 필수입니다.");
            }
            if (!seenOrderItemIds.add(orderItemId)) {
                throw new InvalidOrderPaymentRequestException("판매자 환불 항목의 주문 항목 ID는 중복될 수 없습니다.");
            }
        }
    }

    private void validateRefundCommand(PaymentRefundCommand command) {
        if (command == null) {
            throw new InvalidOrderPaymentRequestException("결제 환불 요청은 필수입니다.");
        }
        if (command.orderId() == null) {
            throw new InvalidOrderPaymentRequestException("주문 ID는 필수입니다.");
        }
        if (command.buyerMemberId() == null) {
            throw new InvalidOrderPaymentRequestException("구매자 회원 ID는 필수입니다.");
        }
        if (command.orderCancelRequestId() == null) {
            throw new InvalidOrderPaymentRequestException("주문 취소 요청 ID는 필수입니다.");
        }
        if (command.refundType() == null) {
            throw new InvalidOrderPaymentRequestException("환불 유형은 필수입니다.");
        }
        if (command.items() == null || command.items().isEmpty()) {
            throw new InvalidOrderPaymentRequestException("환불 항목은 비어 있을 수 없습니다.");
        }

        Set<UUID> seenOrderItemIds = new HashSet<>();
        for (PaymentRefundItemCommand item : command.items()) {
            validateRefundItemCommand(item);
            if (!seenOrderItemIds.add(item.orderItemId())) {
                throw new InvalidOrderPaymentRequestException("환불 항목의 주문 항목 ID는 중복될 수 없습니다.");
            }
        }
    }

    private PaymentRefund findExistingRefundByRequestId(UUID orderCancelRequestId) {
        return paymentRefundRepository.findByOrderCancelRequestId(orderCancelRequestId).orElse(null);
    }

    private PaymentRefund saveProcessingRefund(
            PaymentRefundCommand command,
            PaymentRefundMethod paymentRefundMethod,
            long requestedTotalRefundAmount,
            LocalDateTime refundRequestedAt
    ) {
        PaymentRefund processingRefund = PaymentRefund.createProcessing(
                identifierGenerator.generateUuid(),
                command.orderCancelRequestId(),
                command.orderId(),
                command.buyerMemberId(),
                command.refundType(),
                paymentRefundMethod,
                requestedTotalRefundAmount,
                command.reason(),
                refundRequestedAt
        );

        try {
            return paymentRefundRepository.save(processingRefund);
        } catch (DataIntegrityViolationException exception) {
            PaymentRefund existingRefund = findExistingRefundByRequestId(command.orderCancelRequestId());
            if (existingRefund != null) {
                return existingRefund;
            }
            throw exception;
        }
    }

    private void validateRefundItemCommand(PaymentRefundItemCommand item) {
        if (item == null) {
            throw new InvalidOrderPaymentRequestException("환불 항목에 비어 있는 값이 포함될 수 없습니다.");
        }
        if (item.orderItemId() == null) {
            throw new InvalidOrderPaymentRequestException("주문 항목 ID는 필수입니다.");
        }
        if (item.refundAmount() < 0) {
            throw new InvalidOrderPaymentRequestException("환불 금액은 음수일 수 없습니다.");
        }
    }

    private long calculateTotalRefundAmount(List<PaymentRefundItemCommand> items) {
        long totalAmount = 0;
        for (PaymentRefundItemCommand item : items) {
            totalAmount += item.refundAmount();
        }
        if (totalAmount < 0) {
            throw new InvalidOrderPaymentRequestException("총 환불 금액은 음수일 수 없습니다.");
        }
        return totalAmount;
    }

    private PaymentRefundMethod resolvePaymentRefundMethod(List<PaymentRefundItemCommand> itemCommands) {
        List<CardTransaction> originalCardPayments = findOriginalCardPayments(itemCommands);
        if (originalCardPayments.isEmpty()) {
            return PaymentRefundMethod.WALLET;
        }

        int requestedOrderItemCount = itemCommands.stream()
                .map(PaymentRefundItemCommand::orderItemId)
                .collect(java.util.stream.Collectors.toSet())
                .size();

        int cardPaidOrderItemCount = originalCardPayments.stream()
                .map(CardTransaction::getReferenceId)
                .collect(java.util.stream.Collectors.toSet())
                .size();

        if (cardPaidOrderItemCount == requestedOrderItemCount) {
            return PaymentRefundMethod.CARD;
        }

        return PaymentRefundMethod.MIXED;
    }

    private void validateCardRefundReason(
            PaymentRefundMethod paymentRefundMethod,
            String refundReason,
            long totalRefundAmount
    ) {
        if (totalRefundAmount == 0) {
            return;
        }
        if ((paymentRefundMethod == PaymentRefundMethod.CARD || paymentRefundMethod == PaymentRefundMethod.MIXED)
                && (refundReason == null || refundReason.isBlank())) {
            throw new InvalidOrderPaymentRequestException("카드 환불 사유는 필수입니다.");
        }
    }

    private List<PaymentRefundItem> createRequestedRefundItems(
            UUID refundId,
            List<PaymentRefundItemCommand> itemCommands,
            LocalDateTime requestedAt
    ) {
        return itemCommands.stream()
                .map(item -> PaymentRefundItem.createRequested(
                        identifierGenerator.generateUuid(),
                        refundId,
                        item.orderItemId(),
                        item.refundAmount(),
                        requestedAt
                ))
                .toList();
    }

    private PaymentRefundAllocation executeWalletRefund(
            PaymentRefund paymentRefund,
            long refundAmount,
            LocalDateTime refundedAt
    ) {
        if (refundAmount <= 0) {
            throw new InvalidOrderPaymentRequestException("지갑 환불 금액은 0보다 커야 합니다.");
        }
        Wallet buyerWallet = walletRepository.findByMemberId(paymentRefund.getBuyerMemberId())
                .orElseThrow(WalletNotFoundException::new);

        WalletTransaction refundTransaction = buyerWallet.receiveRefund(
                identifierGenerator.generateUuid(),
                new Money(refundAmount),
                paymentRefund.getRefundId(),
                refundedAt
        );
        walletRepository.save(buyerWallet);
        walletTransactionRepository.save(refundTransaction);

        return PaymentRefundAllocation.walletAllocation(
                identifierGenerator.generateUuid(),
                paymentRefund.getRefundId(),
                refundAmount,
                refundTransaction.getId(),
                refundedAt
        );
    }

    private OrderEscrows findRefundableEscrows(
            UUID orderId,
            UUID buyerMemberId,
            Map<UUID, Money> refundAmountByOrderItemId
    ) {
        findOrderPayment(orderId).validateBuyer(buyerMemberId);
        OrderEscrows orderEscrows = new OrderEscrows(
                escrowRepository.findAllByOrderItemIdIn(List.copyOf(refundAmountByOrderItemId.keySet()))
        );
        orderEscrows.validateRefundable(orderId, refundAmountByOrderItemId);
        return orderEscrows;
    }

    private void refundEscrows(
            OrderEscrows orderEscrows,
            UUID orderId,
            Map<UUID, Money> refundAmountByOrderItemId,
            LocalDateTime refundedAt
    ) {
        List<Escrow> refundedEscrows = orderEscrows.refund(orderId, refundAmountByOrderItemId, refundedAt);
        escrowRepository.saveAll(refundedEscrows);
    }

    private Map<UUID, Money> createRefundAmountByOrderItemId(List<PaymentRefundItemCommand> itemCommands) {
        Map<UUID, Money> refundAmountByOrderItemId = new LinkedHashMap<>();
        for (PaymentRefundItemCommand itemCommand : itemCommands) {
            Money refundAmount = new Money(itemCommand.refundAmount());
            refundAmountByOrderItemId.merge(itemCommand.orderItemId(), refundAmount, Money::plus);
        }
        return refundAmountByOrderItemId;
    }

    private OrderPayment findOrderPayment(UUID orderId) {
        return orderPaymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> new InvalidOrderPaymentRequestException("주문 결제를 찾을 수 없습니다. orderId=" + orderId));
    }

    private void validateCardCancellable(List<PaymentRefundItemCommand> itemCommands, UUID buyerMemberId) {
        List<CardTransaction> originalPayments = findOriginalCardPayments(itemCommands);
        Map<UUID, CardTransaction> originalPaymentMap = mapOriginalPaymentsByOrderItemId(originalPayments);
        List<PaymentRefundItemCommand> cardRefundItems = findCardRefundItems(itemCommands, originalPaymentMap);

        validateOriginalCardPayments(findOrderItemIds(cardRefundItems), originalPaymentMap, buyerMemberId);
        validateAndResolveRemainingAmounts(cardRefundItems, originalPaymentMap);
        resolveCardPaymentKey(originalPayments);
    }

    private TossPaymentGateway.TossPaymentCancellation cancelCardPayment(
            PaymentRefund refund,
            List<PaymentRefundItemCommand> itemCommands
    ) {
        List<CardTransaction> originalPayments = findOriginalCardPayments(itemCommands);
        Map<UUID, CardTransaction> originalPaymentMap = mapOriginalPaymentsByOrderItemId(originalPayments);
        List<PaymentRefundItemCommand> cardRefundItems = findCardRefundItems(itemCommands, originalPaymentMap);

        return tossPaymentGateway.cancel(
                resolveCardPaymentKey(originalPayments),
                refund.getRefundReason(),
                calculateTotalRefundAmount(cardRefundItems),
                refund.getRefundId()
        );
    }

    private List<PaymentRefundAllocation> recordCardRefund(
            PaymentRefund refund,
            List<PaymentRefundItemCommand> itemCommands,
            long canceledAmount,
            LocalDateTime canceledAt,
            LocalDateTime refundedAt
    ) {
        List<CardTransaction> originalPayments = findOriginalCardPayments(itemCommands);
        Map<UUID, CardTransaction> originalPaymentMap = mapOriginalPaymentsByOrderItemId(originalPayments);
        List<PaymentRefundItemCommand> cardRefundItems = findCardRefundItems(itemCommands, originalPaymentMap);
        List<PaymentRefundItemCommand> walletRefundItems = findWalletRefundItems(itemCommands, originalPaymentMap);

        validateOriginalCardPayments(findOrderItemIds(cardRefundItems), originalPaymentMap, refund.getBuyerMemberId());

        long cardRefundAmount = calculateTotalRefundAmount(cardRefundItems);
        UUID cardCancelTransactionGroupId = recordCardCancellation(
                refund,
                cardRefundItems,
                originalPaymentMap,
                cardRefundAmount,
                canceledAmount,
                canceledAt
        );

        List<PaymentRefundAllocation> allocations = new ArrayList<>();
        allocations.add(PaymentRefundAllocation.cardAllocation(
                identifierGenerator.generateUuid(),
                refund.getRefundId(),
                cardRefundAmount,
                cardCancelTransactionGroupId,
                refundedAt
        ));
        if (!walletRefundItems.isEmpty()) {
            long walletRefundAmount = calculateTotalRefundAmount(walletRefundItems);
            allocations.add(executeWalletRefund(refund, walletRefundAmount, refundedAt));
        }
        return allocations;
    }

    private List<PaymentRefundItemCommand> findCardRefundItems(
            List<PaymentRefundItemCommand> itemCommands,
            Map<UUID, CardTransaction> originalPaymentMap
    ) {
        return itemCommands.stream()
                .filter(itemCommand -> originalPaymentMap.containsKey(itemCommand.orderItemId()))
                .toList();
    }

    private List<PaymentRefundItemCommand> findWalletRefundItems(
            List<PaymentRefundItemCommand> itemCommands,
            Map<UUID, CardTransaction> originalPaymentMap
    ) {
        return itemCommands.stream()
                .filter(itemCommand -> !originalPaymentMap.containsKey(itemCommand.orderItemId()))
                .toList();
    }

    private List<UUID> findOrderItemIds(List<PaymentRefundItemCommand> itemCommands) {
        return itemCommands.stream()
                .map(PaymentRefundItemCommand::orderItemId)
                .distinct()
                .toList();
    }

    private List<CardTransaction> findOriginalCardPayments(List<PaymentRefundItemCommand> itemCommands) {
        return cardTransactionRepository.findSuccessfulPaymentsByOrderItemIds(findOrderItemIds(itemCommands));
    }

    private UUID recordCardCancellation(
            PaymentRefund paymentRefund,
            List<PaymentRefundItemCommand> cardRefundItems,
            Map<UUID, CardTransaction> originalPaymentMap,
            long expectedAmount,
            long canceledAmount,
            LocalDateTime canceledAt
    ) {
        Map<UUID, Long> remainingAmountByOrderItemId = validateAndResolveRemainingAmounts(
                cardRefundItems,
                originalPaymentMap
        );
        validateCardCancellationAmount(expectedAmount, canceledAmount);

        UUID cancelTransactionGroupId = identifierGenerator.generateUuid();
        CardTransactionCancelScope cancelScope = paymentRefund.getRefundType() == PaymentRefundType.FULL
                ? CardTransactionCancelScope.FULL
                : CardTransactionCancelScope.PARTIAL;

        List<CardTransaction> cancelTransactions = cardRefundItems.stream()
                .map(itemCommand -> createApprovedCancelTransaction(
                        cancelTransactionGroupId,
                        originalPaymentMap.get(itemCommand.orderItemId()),
                        itemCommand.refundAmount(),
                        remainingAmountByOrderItemId.get(itemCommand.orderItemId()),
                        cancelScope,
                        paymentRefund.getRefundReason(),
                        canceledAt
                ))
                .toList();
        cardTransactionRepository.saveAll(cancelTransactions);
        return cancelTransactionGroupId;
    }

    private Map<UUID, Long> validateAndResolveRemainingAmounts(
            List<PaymentRefundItemCommand> cardRefundItems,
            Map<UUID, CardTransaction> originalPaymentMap
    ) {
        List<UUID> originalTransactionIds = originalPaymentMap.values().stream()
                .map(CardTransaction::getCardTransactionId)
                .distinct()
                .toList();

        List<CardTransaction> successfulCancels = cardTransactionRepository.findSuccessfulCancelsByRelatedTransactionIds(
                originalTransactionIds
        );
        Map<UUID, Long> remainingAmountByOriginalTransactionId = resolveRemainingAmountByOriginalTransactionId(
                originalPaymentMap,
                successfulCancels
        );

        Map<UUID, Long> remainingAmountByOrderItemId = new HashMap<>();
        for (PaymentRefundItemCommand cardRefundItem : cardRefundItems) {
            CardTransaction originalPayment = Objects.requireNonNull(originalPaymentMap.get(cardRefundItem.orderItemId()));
            UUID originalTransactionId = originalPayment.getCardTransactionId();
            Long currentRemainingAmount = remainingAmountByOriginalTransactionId.get(originalTransactionId);
            if (currentRemainingAmount == null) {
                throw new InvalidOrderPaymentRequestException("주문 항목의 남은 카드 결제 금액을 찾을 수 없습니다. orderItemId=" + cardRefundItem.orderItemId());
            }
            if (cardRefundItem.refundAmount() > currentRemainingAmount) {
                throw new InvalidOrderPaymentRequestException("카드 환불 금액이 남은 결제 금액을 초과합니다. orderItemId=" + cardRefundItem.orderItemId());
            }

            long nextRemainingAmount = currentRemainingAmount - cardRefundItem.refundAmount();
            remainingAmountByOriginalTransactionId.put(originalTransactionId, nextRemainingAmount);
            remainingAmountByOrderItemId.put(cardRefundItem.orderItemId(), nextRemainingAmount);
        }
        return remainingAmountByOrderItemId;
    }

    private Map<UUID, Long> resolveRemainingAmountByOriginalTransactionId(
            Map<UUID, CardTransaction> originalPaymentMap,
            List<CardTransaction> successfulCancels
    ) {
        Map<UUID, Long> canceledAmountByOriginalTransactionId = new HashMap<>();
        for (CardTransaction successfulCancel : successfulCancels) {
            UUID originalTransactionId = successfulCancel.getRelatedTransactionId();
            if (originalTransactionId == null) {
                continue;
            }
            canceledAmountByOriginalTransactionId.merge(
                    originalTransactionId,
                    resolveApprovedAmount(successfulCancel),
                    Long::sum
            );
        }

        Map<UUID, Long> remainingAmountByOriginalTransactionId = new HashMap<>();
        for (CardTransaction originalPayment : originalPaymentMap.values()) {
            long originalApprovedAmount = resolveApprovedAmount(originalPayment);
            long canceledAmount = canceledAmountByOriginalTransactionId.getOrDefault(
                    originalPayment.getCardTransactionId(),
                    0L
            );
            long remainingAmount = originalApprovedAmount - canceledAmount;
            if (remainingAmount < 0) {
                throw new InvalidOrderPaymentRequestException("남은 카드 결제 금액이 올바르지 않습니다. orderItemId=" + originalPayment.getReferenceId());
            }
            remainingAmountByOriginalTransactionId.put(originalPayment.getCardTransactionId(), remainingAmount);
        }
        return remainingAmountByOriginalTransactionId;
    }

    private long resolveApprovedAmount(CardTransaction cardTransaction) {
        Long approvedAmount = cardTransaction.getApprovedAmount();
        if (approvedAmount != null && approvedAmount > 0) {
            return approvedAmount;
        }
        long requestedAmount = cardTransaction.getRequestedAmount();
        if (requestedAmount > 0) {
            return requestedAmount;
        }
        throw new InvalidOrderPaymentRequestException("카드 거래 금액이 올바르지 않습니다.");
    }

    private Map<UUID, CardTransaction> mapOriginalPaymentsByOrderItemId(List<CardTransaction> originalPayments) {
        Map<UUID, CardTransaction> paymentMap = new HashMap<>();
        for (CardTransaction originalPayment : originalPayments) {
            paymentMap.put(originalPayment.getReferenceId(), originalPayment);
        }
        return paymentMap;
    }

    private void validateOriginalCardPayments(
            List<UUID> orderItemIds,
            Map<UUID, CardTransaction> originalPaymentMap,
            UUID buyerMemberId
    ) {
        for (UUID orderItemId : orderItemIds) {
            CardTransaction originalPayment = originalPaymentMap.get(orderItemId);
            if (originalPayment == null) {
                throw new InvalidOrderPaymentRequestException("원본 카드 결제 내역을 찾을 수 없습니다. orderItemId=" + orderItemId);
            }
            if (!Objects.equals(originalPayment.getBuyerMemberId(), buyerMemberId)) {
                throw new InvalidOrderPaymentRequestException("원본 카드 결제의 구매자 회원 ID가 요청과 일치하지 않습니다.");
            }
        }
    }

    private String resolveCardPaymentKey(List<CardTransaction> originalPayments) {
        if (originalPayments.isEmpty()) {
            throw new InvalidOrderPaymentRequestException("원본 카드 결제 내역이 필요합니다.");
        }
        String paymentKey = originalPayments.get(0).getPgPaymentKey();
        if (paymentKey == null || paymentKey.isBlank()) {
            throw new InvalidOrderPaymentRequestException("원본 카드 결제의 paymentKey가 없습니다.");
        }
        for (CardTransaction originalPayment : originalPayments) {
            if (!Objects.equals(paymentKey, originalPayment.getPgPaymentKey())) {
                throw new InvalidOrderPaymentRequestException("환불 요청에 서로 다른 paymentKey가 포함되어 있습니다.");
            }
        }
        return paymentKey;
    }

    private void validateCardCancellationAmount(long expectedAmount, long canceledAmount) {
        if (expectedAmount != canceledAmount) {
            throw new InvalidOrderPaymentRequestException("카드 취소 금액이 요청 금액과 일치하지 않습니다.");
        }
    }

    private CardTransaction createApprovedCancelTransaction(
            UUID cancelTransactionGroupId,
            CardTransaction originalPayment,
            long cancelAmount,
            long remainingAmount,
            CardTransactionCancelScope cancelScope,
            String cancelReason,
            LocalDateTime canceledAt
    ) {
        CardTransaction cancelTransaction = CardTransaction.pendingCancel(
                identifierGenerator.generateUuid(),
                cancelTransactionGroupId,
                originalPayment.getCardTransactionId(),
                originalPayment.getReferenceId(),
                originalPayment.getBuyerMemberId(),
                originalPayment.getPgOrderId(),
                originalPayment.getPgPaymentKey(),
                cancelScope,
                cancelAmount,
                cancelReason,
                canceledAt
        );
        cancelTransaction.approve(
                Objects.requireNonNull(originalPayment.getPgPaymentKey()),
                cancelAmount,
                remainingAmount,
                canceledAt
        );
        return cancelTransaction;
    }

    private void markAllRefundItemsSucceeded(List<PaymentRefundItem> paymentRefundItems, LocalDateTime updatedAt) {
        for (PaymentRefundItem paymentRefundItem : paymentRefundItems) {
            paymentRefundItem.markSucceeded(updatedAt);
        }
    }

    private void markAllRefundItemsFailed(List<PaymentRefundItem> paymentRefundItems, String failureReason, LocalDateTime updatedAt) {
        for (PaymentRefundItem paymentRefundItem : paymentRefundItems) {
            paymentRefundItem.markFailed(failureReason, updatedAt);
        }
    }

    private void updateOrderPaymentStatusAfterRefundSucceeded(UUID orderId) {
        OrderPayment orderPayment = orderPaymentRepository.findByOrderId(orderId).orElse(null);
        if (orderPayment == null) {
            return;
        }

        long totalRefundedAmount = paymentRefundRepository.findAllByOrderIdAndRefundStatus(orderId, PaymentRefundStatus.SUCCEEDED)
                .stream()
                .mapToLong(PaymentRefund::getTotalRefundAmount)
                .sum();

        LocalDateTime now = timeProvider.now();
        orderPayment.markRefundStatusByTotalRefundedAmount(totalRefundedAmount, now);
        orderPaymentRepository.save(orderPayment);
    }

    private RefundNextAction announceCompletion(
            PaymentRefund paymentRefund,
            List<PaymentRefundItemCommand> itemCommands,
            CompletionFlow completionFlow
    ) {
        if (completionFlow == CompletionFlow.CANCELLATION_API) {
            return RefundNextAction.NOTIFY_ORDER_SERVICE;
        }
        publishOrderRefundCompletedByKafka(paymentRefund, itemCommands);
        return RefundNextAction.NONE;
    }

    private void notifyOrderCancellationCompletedByApi(UUID orderId, List<PaymentRefundItemCommand> itemCommands) {
        List<UUID> orderItemIds = itemCommands.stream()
                .map(PaymentRefundItemCommand::orderItemId)
                .distinct()
                .toList();

        boolean notified = orderRefundNotificationGateway.notifyRefundCompleted(orderId, orderItemIds);
        if (!notified) {
            log.warn("Order refund completion notification failed. orderId={} orderItemCount={}", orderId, orderItemIds.size());
        }
    }

    private void publishOrderRefundCompletedByKafka(PaymentRefund paymentRefund, List<PaymentRefundItemCommand> itemCommands) {
        List<UUID> orderItemIds = itemCommands.stream()
                .map(PaymentRefundItemCommand::orderItemId)
                .distinct()
                .toList();
        paymentEventPort.announceOrderRefundSucceeded(paymentRefund, orderItemIds);
    }

    private enum CompletionFlow {
        CANCELLATION_API,
        SELLER_REFUND_KAFKA,
        RECOVERY
    }

    private String resolveFailureReason(String failureReason) {
        if (failureReason == null || failureReason.isBlank()) {
            return "refund processing failed";
        }
        return failureReason;
    }

    private PaymentRefundResult createPaymentRefundResult(PaymentRefund paymentRefund, List<PaymentRefundItem> paymentRefundItems) {
        List<PaymentRefundItemResult> itemResults = paymentRefundItems.stream()
                .map(item -> new PaymentRefundItemResult(
                        item.getOrderItemId(),
                        item.getStatus(),
                        item.getRefundAmount()
                ))
                .toList();

        LocalDateTime processedAt = paymentRefund.getCompletedAt() == null
                ? paymentRefund.getUpdatedAt()
                : paymentRefund.getCompletedAt();

        return new PaymentRefundResult(
                paymentRefund.getRefundId(),
                paymentRefund.getOrderId(),
                paymentRefund.getOrderCancelRequestId(),
                paymentRefund.getRefundStatus(),
                paymentRefund.getRefundType(),
                paymentRefund.getTotalRefundAmount(),
                itemResults,
                Objects.requireNonNull(processedAt)
        );
    }
}
