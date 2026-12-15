package com.goods.payment.domain.entity;

import com.goods.payment.domain.enumtype.PaymentAllocationMethod;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.model.MoneyConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "payment_refund_allocation", schema = "payment")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PaymentRefundAllocation {

    @Id
    @Column(name = "refund_allocation_id", nullable = false, updatable = false)
    private UUID refundAllocationId;

    @Column(name = "refund_id", nullable = false, updatable = false)
    private UUID refundId;

    @Enumerated(EnumType.STRING)
    @Column(name = "method", nullable = false, length = 20, updatable = false)
    private PaymentAllocationMethod method;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "amount", nullable = false, updatable = false)
    private Money amount;

    @Column(name = "card_cancel_transaction_group_id", updatable = false)
    private UUID cardCancelTransactionGroupId;

    @Column(name = "wallet_refund_transaction_id", updatable = false)
    private UUID walletRefundTransactionId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private PaymentRefundAllocation(
            UUID refundAllocationId,
            UUID refundId,
            PaymentAllocationMethod method,
            Money amount,
            UUID cardCancelTransactionGroupId,
            UUID walletRefundTransactionId,
            LocalDateTime createdAt
    ) {
        this.refundAllocationId = Objects.requireNonNull(refundAllocationId);
        this.refundId = Objects.requireNonNull(refundId);
        this.method = Objects.requireNonNull(method);
        this.amount = validatePositiveAmount(amount);
        this.cardCancelTransactionGroupId = cardCancelTransactionGroupId;
        this.walletRefundTransactionId = walletRefundTransactionId;
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    public static PaymentRefundAllocation walletAllocation(
            UUID refundAllocationId,
            UUID refundId,
            Money amount,
            UUID walletRefundTransactionId,
            LocalDateTime createdAt
    ) {
        return new PaymentRefundAllocation(
                refundAllocationId,
                refundId,
                PaymentAllocationMethod.WALLET,
                amount,
                null,
                Objects.requireNonNull(walletRefundTransactionId),
                createdAt
        );
    }

    public static PaymentRefundAllocation cardAllocation(
            UUID refundAllocationId,
            UUID refundId,
            Money amount,
            UUID cardCancelTransactionGroupId,
            LocalDateTime createdAt
    ) {
        return new PaymentRefundAllocation(
                refundAllocationId,
                refundId,
                PaymentAllocationMethod.CARD,
                amount,
                Objects.requireNonNull(cardCancelTransactionGroupId),
                null,
                createdAt
        );
    }

    private static Money validatePositiveAmount(Money amount) {
        if (!Objects.requireNonNull(amount).isPositive()) {
            throw new IllegalArgumentException("환불 배분 금액은 0보다 커야 합니다.");
        }
        return amount;
    }
}

