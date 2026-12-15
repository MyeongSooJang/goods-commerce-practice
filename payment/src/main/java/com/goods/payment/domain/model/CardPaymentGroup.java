package com.goods.payment.domain.model;

import com.goods.payment.domain.entity.CardTransaction;
import com.goods.payment.domain.service.IdentifierGenerator;
import com.goods.payment.domain.service.OrderPaymentValidationItemData;
import com.goods.payment.domain.service.TossPaymentConfirmation;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public class CardPaymentGroup {

    private final List<CardTransaction> transactions;

    public CardPaymentGroup(List<CardTransaction> transactions) {
        if (transactions == null || transactions.isEmpty()) {
            throw new IllegalArgumentException("카드 결제 묶음에는 거래가 하나 이상 있어야 합니다.");
        }
        this.transactions = List.copyOf(transactions);
    }

    public static CardPaymentGroup startPayment(
            IdentifierGenerator identifierGenerator,
            UUID buyerId,
            UUID orderId,
            String paymentKey,
            List<OrderPaymentValidationItemData> orderItems,
            LocalDateTime requestedAt)
    {
        UUID groupId = identifierGenerator.generateUuid();
        List<CardTransaction> pendingTransactions = orderItems.stream()
                .map(orderItem -> CardTransaction.pendingPayment(
                        identifierGenerator.generateUuid(),
                        groupId,
                        orderItem.orderItemId(),
                        buyerId,
                        orderId.toString(),
                        paymentKey,
                        orderItem.lineAmount().longValueExact(),
                        requestedAt))
                .toList();
        return new CardPaymentGroup(pendingTransactions);
    }

    public void approve(TossPaymentConfirmation confirmation) {
        for (CardTransaction transaction : transactions) {
            transaction.approve(
                    confirmation.paymentKey(),
                    transaction.getRequestedAmount(),
                    0L,
                    confirmation.approvedAt());
        }
    }

    public void fail(String failureReason, LocalDateTime failedAt) {
        for (CardTransaction transaction : transactions) {
            transaction.fail(null, Objects.requireNonNull(failureReason), failedAt);
        }
    }

    public UUID findGroupId() {
        return transactions.get(0).getTransactionGroupId();
    }

    public List<CardTransaction> findTransactions() {
        return transactions;
    }
}
