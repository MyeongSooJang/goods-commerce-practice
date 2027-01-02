package com.goods.payment.application.service;

import com.goods.payment.domain.service.TossPaymentCancellation;
import com.goods.payment.application.dto.PaymentRefundCommand;
import com.goods.payment.application.dto.PaymentRefundItemCommand;
import com.goods.payment.application.dto.PaymentRefundResult;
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
import com.goods.payment.domain.enumtype.PaymentRefundMethod;
import com.goods.payment.domain.enumtype.PaymentRefundStatus;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.model.OrderCardPayments;
import com.goods.payment.domain.model.OrderEscrows;
import com.goods.payment.domain.model.TossPayment;
import com.goods.payment.domain.repository.AuctionDepositRepository;
import com.goods.payment.domain.repository.CardTransactionRepository;
import com.goods.payment.domain.repository.EscrowRepository;
import com.goods.payment.domain.repository.OrderPaymentRepository;
import com.goods.payment.domain.repository.PaymentRefundAllocationRepository;
import com.goods.payment.domain.repository.PaymentRefundItemRepository;
import com.goods.payment.domain.repository.PaymentRefundRepository;
import com.goods.payment.domain.repository.WalletRepository;
import com.goods.payment.domain.repository.WalletTransactionRepository;
import com.goods.payment.domain.service.IdGenerator;
import com.goods.payment.domain.service.TimeProvider;
import com.goods.payment.domain.service.TossPaymentGateway;
import com.goods.payment.application.port.PaymentEventPort;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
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
    private final IdGenerator idGenerator;
    private final TimeProvider timeProvider;
    private final OrderPaymentRepository orderPaymentRepository;
    private final PaymentEventPort paymentEventPort;
    private final TransactionTemplate transactionTemplate;
    private final AuctionDepositRepository auctionDepositRepository;
    private final AuctionDepositForfeitService auctionDepositForfeitService;
    private final AuctionDepositRefundService auctionDepositRefundService;

    public PaymentRefundResult requestCancellation(PaymentRefundCommand command) {
        return refundOnce(command.orderCancelRequestId(), () -> processCancellation(command));
    }

    public PaymentRefundResult requestSellerRefund(SellerRefundCommand command) {
        return refundOnce(command.orderCancelRequestId(), () -> {
            PaymentRefundCommand sellerRefundCommand = transactionTemplate.execute(
                    status -> buildSellerRefundCommandFromEscrow(command)
            );
            return processCancellation(sellerRefundCommand);
        });
    }

    private PaymentRefundResult refundOnce(UUID orderCancelRequestId, Supplier<PaymentRefundResult> refund) {
        PaymentRefund existingRefund = findExistingRefundByRequestId(orderCancelRequestId);
        if (existingRefund != null) {
            return findRefundResult(existingRefund.getId());
        }

        try {
            return refund.get();
        } catch (InvalidOrderPaymentRequestException exception) {
            PaymentRefund concurrentRefund = findExistingRefundByRequestId(orderCancelRequestId);
            if (concurrentRefund == null) {
                throw exception;
            }
            return findRefundResult(concurrentRefund.getId());
        }
    }

    private PaymentRefundResult processCancellation(PaymentRefundCommand command) {
        command.validateNoDuplicateItems();

        PaymentRefundResult started = transactionTemplate.execute(status -> startRefund(command));
        if (started.isProcessing()) {
            return cancelCardAndCompleteRefund(started.refundId());
        }
        return started;
    }

    public PaymentRefundResult recoverProcessingRefund(UUID refundId) {
        PaymentRefund refund = findRefund(refundId);
        if (!refund.isProcessing()) {
            return findRefundResult(refundId);
        }

        List<PaymentRefundItem> items = paymentRefundItemRepository.findAllByRefundId(refundId);
        OrderCardPayments cardPayments = findOrderCardPayments(refund.getOrderId());

        TossPayment tossPayment = tossPaymentGateway.findPayment(cardPayments.findPaymentKey());
        if (cardPayments.isCanceledAtPgButUnrecorded(items, tossPayment)) {
            return transactionTemplate.execute(status -> completeCardRefund(
                    refundId,
                    cardPayments.sumCardRefundAmount(items).amount(),
                    tossPayment.findLastCanceledAt()
            ));
        }
        return transactionTemplate.execute(
                status -> failProcessingRefund(refundId, "Toss에서 카드 취소가 확인되지 않았습니다.")
        );
    }

    private OrderCardPayments findOrderCardPayments(UUID orderId) {
        OrderEscrows orderEscrows = new OrderEscrows(escrowRepository.findAllByOrderId(orderId));
        return findCardPayments(orderEscrows.findOrderItemIds());
    }

    private OrderCardPayments findCardPayments(List<UUID> orderItemIds) {
        List<CardTransaction> payments = cardTransactionRepository.findSuccessfulPaymentsByOrderItemIds(orderItemIds);
        List<UUID> paymentIds = payments.stream()
                .map(CardTransaction::getId)
                .toList();
        List<CardTransaction> cancels = cardTransactionRepository.findSuccessfulCancelsByRelatedTransactionIds(paymentIds);
        return new OrderCardPayments(payments, cancels);
    }

    private PaymentRefundResult cancelCardAndCompleteRefund(UUID refundId) {
        PaymentRefund refund = findRefund(refundId);
        List<PaymentRefundItem> items = paymentRefundItemRepository.findAllByRefundId(refundId);

        TossPaymentCancellation cancellation;
        try {
            cancellation = cancelCardPayment(refund, items);
        } catch (PaymentGatewayRejectedException exception) {
            return transactionTemplate.execute(status -> failProcessingRefund(refundId, exception.getMessage()));
        } catch (RuntimeException exception) {
            log.error("카드 취소 결과를 알 수 없어 환불을 처리 중으로 남깁니다. refundId={}", refundId, exception);
            return findRefundResult(refundId);
        }

        try {
            return transactionTemplate.execute(status -> completeCardRefund(
                    refundId,
                    cancellation.canceledAmount(),
                    cancellation.canceledAt()
            ));
        } catch (RuntimeException exception) {
            log.error("카드 취소 후 환불 완료 처리에 실패해 처리 중으로 남깁니다. refundId={}", refundId, exception);
            return findRefundResult(refundId);
        }
    }

    private PaymentRefundResult startRefund(PaymentRefundCommand command) {
        escrowRepository.lockAllByOrderId(command.orderId());

        if (findExistingRefundByRequestId(command.orderCancelRequestId()) != null) {
            throw new RefundInProgressException(
                    "이미 접수된 환불 요청입니다. orderCancelRequestId=" + command.orderCancelRequestId()
            );
        }

        LocalDateTime requestedAt = timeProvider.now();
        long totalRefundAmount = command.calculateTotalRefundAmount();

        UUID refundId = idGenerator.generateUuid();
        List<PaymentRefundItem> items = createRequestedRefundItems(refundId, command.items(), requestedAt);
        OrderCardPayments cardPayments = findCardPayments(findOrderItemIds(items));
        PaymentRefundMethod paymentMethod = cardPayments.resolveRefundMethod(items);
        command.validateReasonFor(paymentMethod);

        if (command.isZeroRefund()) {
            PaymentRefund refund = saveProcessingRefund(refundId, command, paymentMethod, totalRefundAmount, requestedAt);
            paymentRefundItemRepository.saveAll(items);
            return succeedRefund(refund, items);
        }

        boolean cardCancellationRequired = paymentMethod.requiresCardCancellation();
        OrderEscrows orderEscrows;
        try {
            orderEscrows = findRefundableEscrows(command.orderId(), command.buyerMemberId(), items);
            if (cardCancellationRequired) {
                cardPayments.validateCancelable(items, command.buyerMemberId());
            }
        } catch (RefundInProgressException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            return saveFailedRefund(refundId, command, paymentMethod, totalRefundAmount, items, requestedAt, exception.getMessage());
        }

        PaymentRefund refund = saveProcessingRefund(refundId, command, paymentMethod, totalRefundAmount, requestedAt);
        paymentRefundItemRepository.saveAll(items);

        if (cardCancellationRequired) {
            escrowRepository.saveAll(orderEscrows.startRefund(command.orderId(), items));
            return new PaymentRefundResult(refund, items);
        }

        lockAuctionDeposit(refund);
        LocalDateTime refundedAt = timeProvider.now();
        PaymentRefundAllocation walletAllocation = executeWalletRefund(refund, totalRefundAmount, refundedAt);
        paymentRefundAllocationRepository.saveAll(List.of(walletAllocation));
        refundEscrows(orderEscrows, command.orderId(), items, refundedAt);
        return succeedRefund(refund, items);
    }

    private PaymentRefundResult completeCardRefund(
            UUID refundId,
            long canceledAmount,
            LocalDateTime canceledAt
    ) {
        PaymentRefund refund = findRefund(refundId);
        escrowRepository.lockAllByOrderId(refund.getOrderId());
        refund.validateProcessing();

        List<PaymentRefundItem> items = paymentRefundItemRepository.findAllByRefundId(refundId);
        OrderEscrows orderEscrows = findOrderEscrows(findOrderItemIds(items));

        LocalDateTime refundedAt = timeProvider.now();
        List<PaymentRefundAllocation> allocations = recordCardRefund(
                refund,
                items,
                canceledAmount,
                canceledAt,
                refundedAt
        );
        paymentRefundAllocationRepository.saveAll(allocations);
        refundEscrows(orderEscrows, refund.getOrderId(), items, refundedAt);
        return succeedRefund(refund, items);
    }

    private PaymentRefundResult failProcessingRefund(UUID refundId, String failureReason) {
        PaymentRefund refund = findRefund(refundId);
        escrowRepository.lockAllByOrderId(refund.getOrderId());

        List<PaymentRefundItem> items = paymentRefundItemRepository.findAllByRefundId(refundId);
        if (!refund.isProcessing()) {
            return new PaymentRefundResult(refund, items);
        }

        List<UUID> orderItemIds = items.stream().map(PaymentRefundItem::getOrderItemId).toList();
        OrderEscrows orderEscrows = findOrderEscrows(orderItemIds);
        escrowRepository.saveAll(orderEscrows.cancelRefund());

        LocalDateTime failedAt = timeProvider.now();
        markAllRefundItemsFailed(items, failureReason, failedAt);
        List<PaymentRefundItem> failedItems = paymentRefundItemRepository.saveAll(items);
        refund.markFailed(failedAt, failedAt);
        PaymentRefund failedRefund = paymentRefundRepository.save(refund);
        paymentEventPort.announceOrderRefundResult(failedRefund, failedItems);
        return new PaymentRefundResult(failedRefund, failedItems);
    }

    private PaymentRefundResult succeedRefund(
            PaymentRefund refund,
            List<PaymentRefundItem> items
    ) {
        LocalDateTime succeededAt = timeProvider.now();
        markAllRefundItemsSucceeded(items, succeededAt);
        List<PaymentRefundItem> succeededItems = paymentRefundItemRepository.saveAll(items);

        refund.markSucceeded(succeededAt, succeededAt);
        PaymentRefund succeededRefund = paymentRefundRepository.save(refund);

        settleAuctionDeposit(succeededRefund, succeededAt);
        updateOrderPaymentStatusAfterRefundSucceeded(succeededRefund.getOrderId());
        paymentEventPort.announceOrderRefundResult(succeededRefund, succeededItems);
        return new PaymentRefundResult(succeededRefund, succeededItems);
    }

    private void lockAuctionDeposit(PaymentRefund refund) {
        if (refund.hasAuctionDeposit()) {
            auctionDepositRepository.findHeldByAuctionIdForUpdate(refund.getAuctionId());
        }
    }

    private void settleAuctionDeposit(PaymentRefund refund, LocalDateTime settledAt) {
        if (refund.forfeitsAuctionDeposit()) {
            auctionDepositForfeitService.forfeitCanceledPurchase(refund.getAuctionId(),
                                                                 refund.getBuyerMemberId(),
                                                                 settledAt);
        }
        if (refund.refundsAuctionDeposit()) {
            auctionDepositRefundService.refundReturnedPurchase(refund.getAuctionId(),
                                                               refund.getBuyerMemberId(),
                                                               settledAt);
        }
    }

    private PaymentRefundResult saveFailedRefund(
            UUID refundId,
            PaymentRefundCommand command,
            PaymentRefundMethod paymentMethod,
            long totalRefundAmount,
            List<PaymentRefundItem> items,
            LocalDateTime failedAt,
            String failureReason
    ) {
        PaymentRefund failedRefund = paymentRefundRepository.save(PaymentRefund.createFailed(
                refundId,
                command.orderCancelRequestId(),
                command.orderId(),
                command.buyerMemberId(),
                command.refundType(),
                paymentMethod,
                new Money(totalRefundAmount),
                command.reason(),
                failedAt
        ));
        markAllRefundItemsFailed(items, failureReason, failedAt);
        List<PaymentRefundItem> failedItems = paymentRefundItemRepository.saveAll(items);
        paymentEventPort.announceOrderRefundResult(failedRefund, failedItems);
        return new PaymentRefundResult(failedRefund, failedItems);
    }

    private PaymentRefundResult findRefundResult(UUID refundId) {
        PaymentRefund refund = findRefund(refundId);
        return new PaymentRefundResult(refund, paymentRefundItemRepository.findAllByRefundId(refundId));
    }

    private PaymentRefund findRefund(UUID refundId) {
        return paymentRefundRepository.findById(refundId)
                .orElseThrow(() -> new InvalidOrderPaymentRequestException("환불을 찾을 수 없습니다. refundId=" + refundId));
    }

    private PaymentRefundCommand buildSellerRefundCommandFromEscrow(SellerRefundCommand command) {
        command.validateNoDuplicateItems();

        OrderEscrows orderEscrows = findOrderEscrows(command.orderItemIds());
        orderEscrows.validateSellerRefundable(command.orderId(), command.sellerMemberId(), command.orderItemIds());

        List<PaymentRefundItemCommand> refundItems = new ArrayList<>();
        for (UUID orderItemId : command.orderItemIds()) {
            refundItems.add(new PaymentRefundItemCommand(orderItemId, orderEscrows.findRefundAmount(orderItemId).amount()));
        }

        return new PaymentRefundCommand(
                command.orderId(),
                findOrderPayment(command.orderId()).getBuyerMemberId(),
                command.orderCancelRequestId(),
                command.refundType(),
                command.reason(),
                refundItems,
                command.auctionId(),
                command.auctionDepositHandling()
        );
    }

    private PaymentRefund findExistingRefundByRequestId(UUID orderCancelRequestId) {
        return paymentRefundRepository.findByOrderCancelRequestId(orderCancelRequestId).orElse(null);
    }

    private PaymentRefund saveProcessingRefund(
            UUID refundId,
            PaymentRefundCommand command,
            PaymentRefundMethod paymentRefundMethod,
            long requestedTotalRefundAmount,
            LocalDateTime refundRequestedAt
    ) {
        PaymentRefund processingRefund = PaymentRefund.create(
                refundId,
                command.orderCancelRequestId(),
                command.orderId(),
                command.buyerMemberId(),
                command.refundType(),
                paymentRefundMethod,
                new Money(requestedTotalRefundAmount),
                command.reason(),
                refundRequestedAt,
                command.auctionId(),
                command.auctionDepositHandling()
        );
        return paymentRefundRepository.save(processingRefund);
    }

    private List<PaymentRefundItem> createRequestedRefundItems(
            UUID refundId,
            List<PaymentRefundItemCommand> itemCommands,
            LocalDateTime requestedAt
    ) {
        return itemCommands.stream()
                .map(item -> PaymentRefundItem.createRequested(
                        idGenerator.generateUuid(),
                        refundId,
                        item.orderItemId(),
                        new Money(item.refundAmount()),
                        requestedAt
                ))
                .toList();
    }

    private PaymentRefundAllocation executeWalletRefund(
            PaymentRefund paymentRefund,
            long refundAmount,
            LocalDateTime refundedAt
    ) {
        Wallet buyerWallet = walletRepository.findByMemberIdForUpdate(paymentRefund.getBuyerMemberId())
                .orElseThrow(WalletNotFoundException::new);

        WalletTransaction refundTransaction = buyerWallet.receiveRefund(
                idGenerator.generateUuid(),
                new Money(refundAmount),
                paymentRefund.getId(),
                refundedAt
        );
        walletRepository.save(buyerWallet);
        walletTransactionRepository.save(refundTransaction);

        return PaymentRefundAllocation.walletAllocation(
                idGenerator.generateUuid(),
                paymentRefund.getId(),
                new Money(refundAmount),
                refundTransaction.getId(),
                refundedAt
        );
    }

    private OrderEscrows findRefundableEscrows(
            UUID orderId,
            UUID buyerMemberId,
            List<PaymentRefundItem> refundItems
    ) {
        findOrderPayment(orderId).validateBuyer(buyerMemberId);
        List<UUID> orderItemIds = refundItems.stream()
                .map(PaymentRefundItem::getOrderItemId)
                .toList();
        OrderEscrows orderEscrows = findOrderEscrows(orderItemIds);
        orderEscrows.validateRefundable(orderId, refundItems);
        return orderEscrows;
    }

    private OrderEscrows findOrderEscrows(List<UUID> orderItemIds) {
        return new OrderEscrows(escrowRepository.findAllByOrderItemIdIn(orderItemIds));
    }

    private void refundEscrows(
            OrderEscrows orderEscrows,
            UUID orderId,
            List<PaymentRefundItem> refundItems,
            LocalDateTime refundedAt
    ) {
        List<Escrow> refundedEscrows = orderEscrows.refund(orderId, refundItems, refundedAt);
        escrowRepository.saveAll(refundedEscrows);
    }

    private OrderPayment findOrderPayment(UUID orderId) {
        return orderPaymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> new InvalidOrderPaymentRequestException("주문 결제를 찾을 수 없습니다. orderId=" + orderId));
    }

    private TossPaymentCancellation cancelCardPayment(
            PaymentRefund refund,
            List<PaymentRefundItem> items
    ) {
        OrderCardPayments cardPayments = findCardPayments(findOrderItemIds(items));

        return tossPaymentGateway.cancel(
                cardPayments.findPaymentKey(),
                refund.getRefundReason(),
                cardPayments.sumCardRefundAmount(items).amount(),
                refund.getId()
        );
    }

    private List<PaymentRefundAllocation> recordCardRefund(
            PaymentRefund refund,
            List<PaymentRefundItem> items,
            long canceledAmount,
            LocalDateTime canceledAt,
            LocalDateTime refundedAt
    ) {
        OrderCardPayments cardPayments = findCardPayments(findOrderItemIds(items));

        UUID cancelTransactionGroupId = idGenerator.generateUuid();
        List<CardTransaction> cancelTransactions = cardPayments.cancel(
                refund,
                items,
                canceledAmount,
                cancelTransactionGroupId,
                idGenerator,
                canceledAt
        );
        cardTransactionRepository.saveAll(cancelTransactions);

        return List.of(PaymentRefundAllocation.cardAllocation(
                idGenerator.generateUuid(),
                refund.getId(),
                cardPayments.sumCardRefundAmount(items),
                cancelTransactionGroupId,
                refundedAt
        ));
    }

    private List<UUID> findOrderItemIds(List<PaymentRefundItem> items) {
        return items.stream()
                .map(PaymentRefundItem::getOrderItemId)
                .distinct()
                .toList();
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

        List<PaymentRefund> succeededRefunds = paymentRefundRepository.findAllByOrderIdAndRefundStatus(
                orderId,
                PaymentRefundStatus.SUCCEEDED);
        orderPayment.updateRefundStatus(succeededRefunds, timeProvider.now());
        orderPaymentRepository.save(orderPayment);
    }
}
