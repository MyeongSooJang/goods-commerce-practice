package com.goods.payment.domain.entity;

import com.goods.payment.domain.enumtype.AuctionDepositHandling;
import com.goods.payment.domain.enumtype.CardTransactionCancelScope;
import com.goods.payment.domain.enumtype.PaymentRefundMethod;
import com.goods.payment.domain.enumtype.PaymentRefundStatus;
import com.goods.payment.domain.enumtype.PaymentRefundType;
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
@Table(name = "payment_refund", schema = "payment")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PaymentRefund extends AssignedIdEntity {

    @Id
    @Column(name = "refund_id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "order_cancel_request_id", nullable = false, updatable = false)
    private UUID orderCancelRequestId;

    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Column(name = "buyer_member_id", nullable = false, updatable = false)
    private UUID buyerMemberId;

    @Enumerated(EnumType.STRING)
    @Column(name = "refund_type", nullable = false, length = 30, updatable = false)
    private PaymentRefundType refundType;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, length = 30)
    private PaymentRefundMethod paymentMethod;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "total_refund_amount", nullable = false, updatable = false)
    private Money totalRefundAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "refund_status", nullable = false, length = 30)
    private PaymentRefundStatus refundStatus;

    @Column(name = "refund_reason", length = 255)
    private String refundReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "failed_at")
    private LocalDateTime failedAt;

    @Column(name = "auction_id", updatable = false)
    private UUID auctionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "auction_deposit_handling", length = 20, updatable = false)
    private AuctionDepositHandling auctionDepositHandling;

    private PaymentRefund(
            UUID id,
            UUID orderCancelRequestId,
            UUID orderId,
            UUID buyerMemberId,
            PaymentRefundType refundType,
            PaymentRefundMethod paymentMethod,
            Money totalRefundAmount,
            PaymentRefundStatus refundStatus,
            String refundReason,
            LocalDateTime createdAt,
            LocalDateTime updatedAt,
            LocalDateTime completedAt,
            LocalDateTime failedAt,
            UUID auctionId,
            AuctionDepositHandling auctionDepositHandling
    ) {
        this.id = Objects.requireNonNull(id);
        this.orderCancelRequestId = Objects.requireNonNull(orderCancelRequestId);
        this.orderId = Objects.requireNonNull(orderId);
        this.buyerMemberId = Objects.requireNonNull(buyerMemberId);
        this.refundType = Objects.requireNonNull(refundType);
        this.paymentMethod = Objects.requireNonNull(paymentMethod);
        this.totalRefundAmount = Objects.requireNonNull(totalRefundAmount);
        this.refundStatus = Objects.requireNonNull(refundStatus);
        this.refundReason = refundReason;
        this.createdAt = Objects.requireNonNull(createdAt);
        this.updatedAt = Objects.requireNonNull(updatedAt);
        this.completedAt = completedAt;
        this.failedAt = failedAt;
        AuctionDepositHandling.validatePair(auctionId, auctionDepositHandling);
        this.auctionId = auctionId;
        this.auctionDepositHandling = auctionDepositHandling;
    }

    public static PaymentRefund create(
            UUID id,
            UUID orderCancelRequestId,
            UUID orderId,
            UUID buyerMemberId,
            PaymentRefundType refundType,
            PaymentRefundMethod paymentMethod,
            Money totalRefundAmount,
            String refundReason,
            LocalDateTime requestedAt,
            UUID auctionId,
            AuctionDepositHandling auctionDepositHandling
    ) {
        LocalDateTime now = Objects.requireNonNull(requestedAt);
        return new PaymentRefund(
                id,
                orderCancelRequestId,
                orderId,
                buyerMemberId,
                refundType,
                paymentMethod,
                totalRefundAmount,
                PaymentRefundStatus.PROCESSING,
                refundReason,
                now,
                now,
                null,
                null,
                auctionId,
                auctionDepositHandling
        );
    }

    public static PaymentRefund createFailed(
            UUID id,
            UUID orderCancelRequestId,
            UUID orderId,
            UUID buyerMemberId,
            PaymentRefundType refundType,
            PaymentRefundMethod paymentMethod,
            Money totalRefundAmount,
            String refundReason,
            LocalDateTime failedAt
    ) {
        LocalDateTime now = Objects.requireNonNull(failedAt);
        return new PaymentRefund(
                id,
                orderCancelRequestId,
                orderId,
                buyerMemberId,
                refundType,
                paymentMethod,
                totalRefundAmount,
                PaymentRefundStatus.FAILED,
                refundReason,
                now,
                now,
                null,
                now,
                null,
                null
        );
    }

    public CardTransactionCancelScope findCardCancelScope() {
        return refundType == PaymentRefundType.FULL
                ? CardTransactionCancelScope.FULL
                : CardTransactionCancelScope.PARTIAL;
    }

    public boolean hasAuctionDeposit() {
        return auctionDepositHandling != null;
    }

    public boolean forfeitsAuctionDeposit() {
        return auctionDepositHandling == AuctionDepositHandling.FORFEIT;
    }

    public boolean refundsAuctionDeposit() {
        return auctionDepositHandling == AuctionDepositHandling.REFUND;
    }

    public boolean isProcessing() {
        return refundStatus == PaymentRefundStatus.PROCESSING;
    }

    public boolean isSucceeded() {
        return refundStatus == PaymentRefundStatus.SUCCEEDED;
    }

    public LocalDateTime findProcessedAt() {
        return completedAt == null ? updatedAt : completedAt;
    }

    public void validateProcessing() {
        if (!isProcessing()) {
            throw new IllegalStateException("이미 처리가 끝난 환불입니다. refundId=" + id);
        }
    }

    public void markSucceeded(LocalDateTime completedAt, LocalDateTime updatedAt) {
        if (refundStatus != PaymentRefundStatus.REQUESTED && refundStatus != PaymentRefundStatus.PROCESSING) {
            throw new IllegalStateException("요청 또는 처리 중 상태의 환불만 성공으로 변경할 수 있습니다.");
        }
        this.refundStatus = PaymentRefundStatus.SUCCEEDED;
        this.completedAt = Objects.requireNonNull(completedAt);
        this.failedAt = null;
        this.updatedAt = Objects.requireNonNull(updatedAt);
    }

    public void markFailed(LocalDateTime failedAt, LocalDateTime updatedAt) {
        if (refundStatus == PaymentRefundStatus.SUCCEEDED || refundStatus == PaymentRefundStatus.FAILED) {
            throw new IllegalStateException("완료된 환불은 실패로 변경할 수 없습니다.");
        }
        this.refundStatus = PaymentRefundStatus.FAILED;
        this.failedAt = Objects.requireNonNull(failedAt);
        this.completedAt = null;
        this.updatedAt = Objects.requireNonNull(updatedAt);
    }
}
