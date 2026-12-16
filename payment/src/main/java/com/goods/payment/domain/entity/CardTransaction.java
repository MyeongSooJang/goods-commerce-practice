package com.goods.payment.domain.entity;

import com.goods.payment.common.exception.InvalidOrderPaymentRequestException;
import com.goods.payment.domain.enumtype.CardTransactionCancelScope;
import com.goods.payment.domain.enumtype.CardTransactionReferenceType;
import com.goods.payment.domain.enumtype.CardTransactionStatus;
import com.goods.payment.domain.enumtype.CardTransactionType;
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
@Table(name = "card_transaction", schema = "payment")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CardTransaction extends AssignedIdEntity {

    @Id
    @Column(name = "card_transaction_id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "transaction_group_id", nullable = false, updatable = false)
    private UUID transactionGroupId;

    @Column(name = "related_transaction_id")
    private UUID relatedTransactionId;

    @Column(name = "reference_id", nullable = false, updatable = false)
    private UUID referenceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "reference_type", nullable = false, length = 30, updatable = false)
    private CardTransactionReferenceType referenceType;

    @Column(name = "buyer_member_id", nullable = false, updatable = false)
    private UUID buyerMemberId;

    @Column(name = "pg_order_id", nullable = false, length = 100)
    private String pgOrderId;

    @Column(name = "pg_payment_key", length = 200)
    private String pgPaymentKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false, length = 30, updatable = false)
    private CardTransactionType transactionType;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_status", nullable = false, length = 30)
    private CardTransactionStatus transactionStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "cancel_scope", length = 30)
    private CardTransactionCancelScope cancelScope;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "requested_amount", nullable = false)
    private Money requestedAmount;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "approved_amount")
    private Money approvedAmount;

    @Column(name = "reason", length = 255)
    private String reason;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private LocalDateTime requestedAt;

    @Column(name = "approved_at")
    private LocalDateTime approvedAt;

    private CardTransaction(
            UUID id,
            UUID transactionGroupId,
            UUID relatedTransactionId,
            UUID referenceId,
            CardTransactionReferenceType referenceType,
            UUID buyerMemberId,
            String pgOrderId,
            String pgPaymentKey,
            CardTransactionType transactionType,
            CardTransactionStatus transactionStatus,
            CardTransactionCancelScope cancelScope,
            Money requestedAmount,
            Money approvedAmount,
            String reason,
            LocalDateTime requestedAt,
            LocalDateTime approvedAt
    ) {
        this.id = Objects.requireNonNull(id);
        this.transactionGroupId = Objects.requireNonNull(transactionGroupId);
        this.relatedTransactionId = relatedTransactionId;
        this.referenceId = Objects.requireNonNull(referenceId);
        this.referenceType = Objects.requireNonNull(referenceType);
        this.buyerMemberId = Objects.requireNonNull(buyerMemberId);
        this.pgOrderId = Objects.requireNonNull(pgOrderId);
        this.pgPaymentKey = pgPaymentKey;
        this.transactionType = Objects.requireNonNull(transactionType);
        this.transactionStatus = Objects.requireNonNull(transactionStatus);
        this.cancelScope = cancelScope;
        this.requestedAmount = Objects.requireNonNull(requestedAmount);
        this.approvedAmount = approvedAmount;
        this.reason = reason;
        this.requestedAt = Objects.requireNonNull(requestedAt);
        this.approvedAt = approvedAt;
    }

    public static CardTransaction create(
            UUID id,
            UUID transactionGroupId,
            UUID referenceId,
            UUID buyerMemberId,
            String pgOrderId,
            String pgPaymentKey,
            Money requestedAmount,
            LocalDateTime requestedAt
    ) {
        return new CardTransaction(
                id,
                transactionGroupId,
                null,
                referenceId,
                CardTransactionReferenceType.ORDER_ITEM,
                buyerMemberId,
                pgOrderId,
                Objects.requireNonNull(pgPaymentKey),
                CardTransactionType.PAYMENT,
                CardTransactionStatus.PENDING,
                null,
                requestedAmount,
                null,
                null,
                requestedAt,
                null
        );
    }

    public static CardTransaction create(
            UUID id,
            UUID transactionGroupId,
            UUID relatedTransactionId,
            UUID referenceId,
            UUID buyerMemberId,
            String pgOrderId,
            String pgPaymentKey,
            CardTransactionCancelScope cancelScope,
            Money cancelAmount,
            String reason,
            LocalDateTime requestedAt
    ) {
        return new CardTransaction(
                id,
                transactionGroupId,
                Objects.requireNonNull(relatedTransactionId),
                referenceId,
                CardTransactionReferenceType.ORDER_ITEM,
                buyerMemberId,
                pgOrderId,
                pgPaymentKey,
                CardTransactionType.CANCEL,
                CardTransactionStatus.PENDING,
                Objects.requireNonNull(cancelScope),
                cancelAmount,
                null,
                reason,
                requestedAt,
                null
        );
    }
    public void approve(String pgPaymentKey, Money approvedAmount, LocalDateTime approvedAt) {
        validatePending();
        this.pgPaymentKey = Objects.requireNonNull(pgPaymentKey);
        this.approvedAmount = approvedAmount;
        this.approvedAt = Objects.requireNonNull(approvedAt);
        this.transactionStatus = CardTransactionStatus.SUCCESS;
    }

    public void fail() {
        validatePending();
        this.transactionStatus = CardTransactionStatus.FAILED;
    }

    public Money findPaidAmount() {
        if (approvedAmount == null || !approvedAmount.isPositive()) {
            throw new InvalidOrderPaymentRequestException("승인된 금액이 없는 카드 거래입니다. cardTransactionId=" + id);
        }
        return approvedAmount;
    }

    public boolean isBuyer(UUID memberId) {
        return buyerMemberId.equals(memberId);
    }

    public CardTransaction createApprovedCancel(
            UUID cancelTransactionId,
            UUID cancelTransactionGroupId,
            CardTransactionCancelScope cancelScope,
            Money cancelAmount,
            String cancelReason,
            LocalDateTime canceledAt
    ) {
        CardTransaction cancelTransaction = create(
                cancelTransactionId,
                cancelTransactionGroupId,
                id,
                referenceId,
                buyerMemberId,
                pgOrderId,
                pgPaymentKey,
                cancelScope,
                cancelAmount,
                cancelReason,
                canceledAt
        );
        cancelTransaction.approve(Objects.requireNonNull(pgPaymentKey), cancelAmount, canceledAt);
        return cancelTransaction;
    }

    public boolean isApproved() {
        return transactionStatus == CardTransactionStatus.SUCCESS;
    }

    public boolean isPending() {
        return transactionStatus == CardTransactionStatus.PENDING;
    }

    private void validatePending() {
        if (!isPending()) {
            throw new IllegalStateException("대기 상태의 카드 거래만 변경할 수 있습니다.");
        }
    }
}
