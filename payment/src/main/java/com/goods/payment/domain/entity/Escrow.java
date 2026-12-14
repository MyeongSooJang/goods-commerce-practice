package com.goods.payment.domain.entity;

import com.goods.payment.domain.enumtype.EscrowReferenceType;
import com.goods.payment.domain.enumtype.EscrowStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "escrow", schema = "payment")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
/**
 * 주문 결제 금액을 임시 보관하는 escrow aggregate다.
 * referenceId/referenceType으로 외부 원천 대상을 식별하고, release/refund 상태 전이를 보장한다.
 */
public class Escrow {

    @Id
    @Column(name = "escrow_id", nullable = false, updatable = false)
    private UUID escrowId;

    @Column(name = "order_id", nullable = false)
    private UUID orderId;

    @Column(name = "reference_id", nullable = false)
    private UUID referenceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "reference_type", nullable = false)
    private EscrowReferenceType referenceType;

    @Column(name = "buyer_member_id", nullable = false)
    private UUID buyerMemberId;

    @Column(name = "seller_member_id", nullable = false)
    private UUID sellerMemberId;

    /**
     * 현재 정산 대상으로 남아있는 잔액이다.
     */
    @Column(name = "amount", nullable = false)
    private BigDecimal amount;

    /**
     * 주문 결제 시점의 원본 escrow 금액이다.
     */
    @Column(name = "original_amount", nullable = false)
    private BigDecimal originalAmount;

    /**
     * 누적 환불 금액이다.
     */
    @Column(name = "refunded_amount", nullable = false)
    private BigDecimal refundedAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "escrow_status", nullable = false)
    private EscrowStatus escrowStatus;

    @Column(name = "refunded_at")
    private LocalDateTime refundedAt;

    @Column(name = "released_at")
    private LocalDateTime releasedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    private Escrow(
            UUID escrowId,
            UUID orderId,
            UUID orderItemId,
            UUID buyerMemberId,
            UUID sellerMemberId,
            BigDecimal amount,
            LocalDateTime createdAt
    ) {
        this.escrowId = Objects.requireNonNull(escrowId);
        this.orderId = Objects.requireNonNull(orderId);
        this.referenceId = Objects.requireNonNull(orderItemId);
        this.referenceType = EscrowReferenceType.ORDER_ITEM;
        this.buyerMemberId = Objects.requireNonNull(buyerMemberId);
        this.sellerMemberId = Objects.requireNonNull(sellerMemberId);
        this.amount = amount;
        this.originalAmount = amount;
        this.refundedAmount = BigDecimal.ZERO;
        this.escrowStatus = EscrowStatus.HELD;
        this.createdAt = Objects.requireNonNull(createdAt);
        this.updatedAt = createdAt;
    }

    /**
     * 주문 항목 하나의 판매자 몫을 보관 상태로 만든다.
     */
    public static Escrow hold(
            UUID escrowId,
            UUID orderId,
            UUID orderItemId,
            UUID buyerMemberId,
            UUID sellerMemberId,
            BigDecimal amount,
            LocalDateTime now
    ) {
        return new Escrow(
                escrowId,
                orderId,
                orderItemId,
                buyerMemberId,
                sellerMemberId,
                validatePositiveAmount(amount),
                now
        );
    }

    /**
     * 구매확정으로 판매자 몫이 되는 상태로 바꾼다. 보관 상태에서만 가능하다.
     */
    public void release(LocalDateTime now) {
        validateHeldStatus();
        this.escrowStatus = EscrowStatus.RELEASED;
        this.releasedAt = Objects.requireNonNull(now);
        this.updatedAt = now;
    }

    /**
     * 환불 금액만큼 남은 금액(amount)을 줄인다. 보관 상태에서만 가능하고, 0이 되면 REFUNDED가 된다.
     */
    public void refund(BigDecimal refundAmount, LocalDateTime now) {
        validateHeldStatus();
        BigDecimal validatedRefundAmount = validatePositiveAmount(refundAmount);
        if (validatedRefundAmount.compareTo(amount) > 0) {
            throw new IllegalArgumentException("환불 금액이 에스크로 금액을 초과합니다.");
        }
        Objects.requireNonNull(now);
        this.amount = this.amount.subtract(validatedRefundAmount);
        this.refundedAmount = this.refundedAmount.add(validatedRefundAmount);
        this.updatedAt = now;
        if (this.amount.compareTo(BigDecimal.ZERO) == 0) {
            this.escrowStatus = EscrowStatus.REFUNDED;
            this.refundedAt = now;
        }
    }

    public boolean isHeld() { return escrowStatus == EscrowStatus.HELD; }
    public boolean isReleased() { return escrowStatus == EscrowStatus.RELEASED; }
    public boolean isRefunded() { return escrowStatus == EscrowStatus.REFUNDED; }
    public boolean isOrderItemReference() { return referenceType == EscrowReferenceType.ORDER_ITEM; }

    private void validateHeldStatus() {
        if (!isHeld()) throw new IllegalStateException("보관 상태의 에스크로만 변경할 수 있습니다.");
    }

    private static BigDecimal validatePositiveAmount(BigDecimal amount) {
        Objects.requireNonNull(amount);
        if (amount.compareTo(BigDecimal.ZERO) <= 0) throw new IllegalArgumentException("에스크로 금액은 0보다 커야 합니다.");
        return amount;
    }
}
