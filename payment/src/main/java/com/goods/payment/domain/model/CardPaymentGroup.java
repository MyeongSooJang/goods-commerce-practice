package com.goods.payment.domain.model;

import com.goods.payment.common.exception.CardPaymentInProgressException;
import com.goods.payment.common.exception.InvalidCardPaymentRequestException;
import com.goods.payment.domain.entity.CardTransaction;
import com.goods.payment.domain.service.IdGenerator;
import com.goods.payment.domain.service.OrderPaymentValidationItemData;
import com.goods.payment.domain.service.TossPaymentConfirmation;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class CardPaymentGroup {

    private final List<CardTransaction> transactions;

    public CardPaymentGroup(List<CardTransaction> transactions) {
        if (transactions == null || transactions.isEmpty()) {
            throw new IllegalArgumentException("카드 결제 묶음에는 거래가 하나 이상 있어야 합니다.");
        }
        this.transactions = List.copyOf(transactions);
    }

    public static Optional<CardPaymentGroup> findApproved(List<CardTransaction> payments) {
        List<CardTransaction> approved = payments.stream()
                .filter(CardTransaction::isApproved)
                .toList();
        if (approved.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new CardPaymentGroup(approved));
    }

    public static CardPaymentGroup create(
            IdGenerator idGenerator,
            List<CardTransaction> previousPayments,
            UUID buyerId,
            UUID orderId,
            String paymentKey,
            List<OrderPaymentValidationItemData> orderItems,
            LocalDateTime requestedAt)
    {
        validateStartable(previousPayments);
        UUID groupId = idGenerator.generateUuid();
        List<CardTransaction> pendingTransactions = orderItems.stream()
                .map(orderItem -> CardTransaction.create(
                        idGenerator.generateUuid(),
                        groupId,
                        orderItem.orderItemId(),
                        buyerId,
                        orderId.toString(),
                        paymentKey,
                        new Money(orderItem.lineAmount().longValueExact()),
                        requestedAt))
                .toList();
        return new CardPaymentGroup(pendingTransactions);
    }

    private static void validateStartable(List<CardTransaction> previousPayments) {
        boolean hasActivePayment = previousPayments.stream()
                .anyMatch(payment -> payment.isPending() || payment.isApproved());
        if (hasActivePayment) {
            throw new CardPaymentInProgressException("같은 주문의 카드 결제가 이미 진행 중이거나 승인되었습니다.");
        }
    }

    public void validateRetryOf(UUID buyerId, Money amount) {
        boolean sameBuyer = transactions.stream().allMatch(transaction -> transaction.isBuyer(buyerId));
        if (!sameBuyer) {
            throw new InvalidCardPaymentRequestException("이미 승인된 카드 결제의 구매자와 요청 구매자가 다릅니다.");
        }
        if (!findApprovedAmount().equals(amount)) {
            throw new InvalidCardPaymentRequestException("이미 승인된 카드 결제 금액과 요청 금액이 다릅니다.");
        }
    }

    public boolean isSupersededBy(List<CardTransaction> orderPayments) {
        return findApproved(orderPayments).isPresent();
    }

    public boolean isPending() {
        return transactions.stream().allMatch(CardTransaction::isPending);
    }

    public UUID findBuyerId() {
        return transactions.get(0).getBuyerMemberId();
    }

    public UUID findOrderId() {
        return UUID.fromString(transactions.get(0).getPgOrderId());
    }

    public String findPaymentKey() {
        return transactions.get(0).getPgPaymentKey();
    }

    public Money findRequestedAmount() {
        return transactions.stream()
                .map(CardTransaction::getRequestedAmount)
                .reduce(Money.ZERO, Money::plus);
    }

    public Money findApprovedAmount() {
        return transactions.stream()
                .map(CardTransaction::findPaidAmount)
                .reduce(Money.ZERO, Money::plus);
    }

    public LocalDateTime findApprovedAt() {
        return transactions.get(0).getApprovedAt();
    }

    public void approve(TossPaymentConfirmation confirmation) {
        for (CardTransaction transaction : transactions) {
            transaction.approve(
                    confirmation.paymentKey(),
                    transaction.getRequestedAmount(),
                    confirmation.approvedAt());
        }
    }

    public void fail() {
        for (CardTransaction transaction : transactions) {
            transaction.fail();
        }
    }

    public UUID findGroupId() {
        return transactions.get(0).getTransactionGroupId();
    }

    public List<CardTransaction> findTransactions() {
        return transactions;
    }
}
