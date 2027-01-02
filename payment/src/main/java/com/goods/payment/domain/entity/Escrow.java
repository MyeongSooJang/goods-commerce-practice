package com.goods.payment.domain.entity;

import com.goods.payment.domain.enumtype.EscrowStatus;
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
@Table(name = "escrow", schema = "payment")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
/**
 * 주문 항목 하나의 판매자 몫을 구매확정까지 보관하는 escrow다.
 * 보관(HELD) 뒤에 구매확정으로 풀리거나(RELEASED) 남은 금액 전체가 환불된다(REFUNDED).
 * 환불을 시작하면 처리 중(PROCESSING)이 되어 다른 환불이나 구매확정이 끼어들 수 없고, 환불이 실패하면 보관으로 돌아간다.
 */
public class Escrow extends AssignedIdEntity {

    @Id
    @Column(name = "escrow_id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "order_id", nullable = false)
    private UUID orderId;

    @Column(name = "order_item_id", nullable = false, updatable = false, unique = true)
    private UUID orderItemId;

    @Column(name = "seller_member_id", nullable = false)
    private UUID sellerMemberId;

    /**
     * 현재 정산 대상으로 남아있는 잔액이다.
     */
    @Convert(converter = MoneyConverter.class)
    @Column(name = "amount", nullable = false)
    private Money amount;

    /**
     * 주문 결제 시점의 원본 escrow 금액이다.
     */
    @Convert(converter = MoneyConverter.class)
    @Column(name = "original_amount", nullable = false)
    private Money originalAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "escrow_status", nullable = false)
    private EscrowStatus escrowStatus;

    @Column(name = "refunded_at")
    private LocalDateTime refundedAt;

    @Column(name = "released_at")
    private LocalDateTime releasedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private Escrow(
            UUID id,
            UUID orderId,
            UUID orderItemId,
            UUID sellerMemberId,
            Money amount,
            LocalDateTime createdAt
    ) {
        this.id = Objects.requireNonNull(id);
        this.orderId = Objects.requireNonNull(orderId);
        this.orderItemId = Objects.requireNonNull(orderItemId);
        this.sellerMemberId = Objects.requireNonNull(sellerMemberId);
        this.amount = amount;
        this.originalAmount = amount;
        this.escrowStatus = EscrowStatus.HELD;
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    /**
     * 주문 항목 하나의 판매자 몫을 보관 상태로 만든다.
     */
    public static Escrow hold(
            UUID id,
            UUID orderId,
            UUID orderItemId,
            UUID sellerMemberId,
            Money amount,
            LocalDateTime now
    ) {
        return new Escrow(
                id,
                orderId,
                orderItemId,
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
    }

    public void addAuctionDeposit(Money depositAmount) {
        validateHeldStatus();
        this.amount = amount.plus(validatePositiveAmount(depositAmount));
    }

    /**
     * 환불을 시작해 처리 중으로 바꾼다. 보관 상태에서만 가능하다.
     */
    public void startRefund() {
        validateHeldStatus();
        this.escrowStatus = EscrowStatus.PROCESSING;
    }

    /**
     * 실패한 환불을 되돌려 보관 상태로 돌아간다. 처리 중인 에스크로만 가능하다.
     */
    public void cancelRefund() {
        if (!isProcessing()) throw new IllegalStateException("환불 처리 중인 에스크로만 되돌릴 수 있습니다.");
        this.escrowStatus = EscrowStatus.HELD;
    }

    /**
     * 남은 금액 전체를 환불하고 REFUNDED가 된다. 보관 또는 처리 중인 상태에서만 가능하고, 일부만 환불할 수는 없다.
     */
    public void refund(Money refundAmount, LocalDateTime now) {
        validateRefundCompletable(refundAmount);
        this.amount = Money.ZERO;
        this.escrowStatus = EscrowStatus.REFUNDED;
        this.refundedAt = Objects.requireNonNull(now);
    }

    /**
     * 환불을 시작할 수 있는지 확인한다. 아무것도 바꾸지 않는다.
     */
    public void validateRefundable(Money refundAmount) {
        validateHeldStatus();
        validateRefundAmount(refundAmount);
    }

    /**
     * 환불을 끝낼 수 있는지 확인한다. 아무것도 바꾸지 않는다.
     */
    public void validateRefundCompletable(Money refundAmount) {
        validateHeldOrProcessingStatus();
        validateRefundAmount(refundAmount);
    }

    private void validateRefundAmount(Money refundAmount) {
        validatePositiveAmount(refundAmount);
        if (!amount.isEnough(refundAmount)) {
            throw new IllegalArgumentException("환불 금액이 에스크로 금액을 초과합니다.");
        }
        if (!amount.equals(refundAmount)) {
            throw new IllegalArgumentException("에스크로는 남은 금액 전체만 환불할 수 있습니다.");
        }
    }

    public boolean isHeld() { return escrowStatus == EscrowStatus.HELD; }
    public boolean isProcessing() { return escrowStatus == EscrowStatus.PROCESSING; }
    public boolean isReleased() { return escrowStatus == EscrowStatus.RELEASED; }
    public boolean isRefunded() { return escrowStatus == EscrowStatus.REFUNDED; }
    public boolean isRefundCompletable() { return isHeld() || isProcessing(); }
    public boolean hasAuctionDeposit() { return amount.isGreaterThan(originalAmount); }

    private void validateHeldStatus() {
        if (!isHeld()) throw new IllegalStateException("보관 상태의 에스크로만 변경할 수 있습니다.");
    }

    private void validateHeldOrProcessingStatus() {
        if (!isRefundCompletable()) throw new IllegalStateException("보관 또는 환불 처리 중인 에스크로만 환불할 수 있습니다.");
    }

    private static Money validatePositiveAmount(Money amount) {
        Objects.requireNonNull(amount);
        if (!amount.isPositive()) throw new IllegalArgumentException("에스크로 금액은 0보다 커야 합니다.");
        return amount;
    }
}
