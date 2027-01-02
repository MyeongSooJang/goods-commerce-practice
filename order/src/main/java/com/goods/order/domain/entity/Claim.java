package com.goods.order.domain.entity;

import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.enumtype.AuctionDepositHandling;
import com.goods.order.domain.enumtype.ClaimStatus;
import com.goods.order.domain.enumtype.ClaimType;
import com.goods.order.domain.enumtype.RequesterType;
import com.goods.order.domain.enumtype.ResponsibilityType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

@Getter
@Entity
@Table(name = "claims", schema = "order_service")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Claim {

    private static final String REFUND_FAILED_REASON = "환불에 실패해 취소되지 않았습니다.";

    private static final String PAYMENT_REFUND_REASON = "취소되었거나 결제 기한이 지난 주문의 결제 금액 환불";
    private static final String PAYMENT_REFUND_FAILED_REASON = "결제 금액을 환불하지 못했습니다.";

    @Id
    @Column(name = "claim_id", nullable = false, updatable = false)
    private UUID claimId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_item_id", nullable = false)
    private OrderItem orderItem;

    @Column(name = "seller_id", nullable = false)
    private UUID sellerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private ClaimType type;

    @Column(name = "reason", nullable = false, length = 100)
    private String reason;

    @Column(name = "detail_reason", length = 500)
    private String detailReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ClaimStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "requester_type", nullable = false, length = 20)
    private RequesterType requesterType;

    @Enumerated(EnumType.STRING)
    @Column(name = "responsibility_type", length = 20)
    private ResponsibilityType responsibilityType;

    @Column(name = "reject_reason", length = 500)
    private String rejectReason;

    @Column(name = "refund_request_id")
    private UUID refundRequestId;

    @Column(name = "requested_at", nullable = false)
    private LocalDateTime requestedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    private Claim(
            UUID claimId,
            OrderItem orderItem,
            UUID sellerId,
            ClaimType type,
            String reason,
            String detailReason,
            ClaimStatus status,
            RequesterType requesterType,
            ResponsibilityType responsibilityType,
            String rejectReason,
            LocalDateTime requestedAt,
            LocalDateTime completedAt,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.claimId = Objects.requireNonNull(claimId);
        this.orderItem = Objects.requireNonNull(orderItem);
        this.sellerId = Objects.requireNonNull(sellerId);
        this.type = Objects.requireNonNull(type);
        this.reason = Objects.requireNonNull(reason);
        this.detailReason = detailReason;
        this.status = Objects.requireNonNull(status);
        this.requesterType = Objects.requireNonNull(requesterType);
        this.responsibilityType = responsibilityType;
        this.rejectReason = rejectReason;
        this.requestedAt = Objects.requireNonNull(requestedAt);
        this.completedAt = completedAt;
        this.createdAt = Objects.requireNonNull(createdAt);
        this.updatedAt = Objects.requireNonNull(updatedAt);
    }

    public static Claim create(
            OrderItem orderItem,
            UUID sellerId,
            ClaimType type,
            String reason,
            String detailReason,
            RequesterType requesterType,
            ResponsibilityType responsibilityType
    ) {
        LocalDateTime now = LocalDateTime.now();
        return new Claim(
                UUID.randomUUID(),
                orderItem,
                sellerId,
                type,
                reason,
                detailReason,
                ClaimStatus.REQUESTED,
                requesterType,
                responsibilityType,
                null,
                now,
                null,
                now,
                now
        );
    }

    public static Claim createPaymentRefund(OrderItem orderItem,
                                            UUID refundRequestId,
                                            LocalDateTime now)
    {
        Claim claim = new Claim(
                UUID.randomUUID(),
                orderItem,
                orderItem.getSellerId(),
                ClaimType.PAYMENT_REFUND,
                PAYMENT_REFUND_REASON,
                null,
                ClaimStatus.REFUND_PROCESSING,
                RequesterType.ADMIN,
                null,
                null,
                now,
                null,
                now,
                now
        );
        claim.refundRequestId = Objects.requireNonNull(refundRequestId);
        return claim;
    }

    public void assignResponsibility(ResponsibilityType type) {
        this.responsibilityType = Objects.requireNonNull(type);
        this.updatedAt = LocalDateTime.now();
    }

    public void startRefund(UUID refundRequestId, LocalDateTime now) {
        if (this.status != ClaimStatus.REQUESTED) {
            throw new IllegalStateException("요청 상태의 클레임만 환불을 시작할 수 있습니다.");
        }
        if (isCancel()) {
            orderItem.startCancel(now);
        }
        this.refundRequestId = Objects.requireNonNull(refundRequestId);
        this.status = ClaimStatus.REFUND_PROCESSING;
        this.updatedAt = now;
    }

    public void completeRefund(LocalDateTime now) {
        validateRefundProcessing();
        if (isCancel()) {
            orderItem.completeCancel(now);
        } else if (isReturn()) {
            orderItem.completeReturn(now);
        }
        this.status = ClaimStatus.COMPLETED;
        this.completedAt = now;
        this.updatedAt = now;
    }

    public void failRefund(LocalDateTime now) {
        validateRefundProcessing();
        this.updatedAt = now;
        if (isReturn()) {
            this.status = ClaimStatus.REQUESTED;
            return;
        }
        if (isCancel()) {
            orderItem.failCancel(now);
        }
        this.status = ClaimStatus.REJECTED;
        this.rejectReason = isPaymentRefund() ? PAYMENT_REFUND_FAILED_REASON : REFUND_FAILED_REASON;
        this.completedAt = now;
    }

    public void restartPaymentRefund(UUID refundRequestId, LocalDateTime now) {
        validatePaymentRefundRetryable();
        this.refundRequestId = Objects.requireNonNull(refundRequestId);
        this.status = ClaimStatus.REFUND_PROCESSING;
        this.rejectReason = null;
        this.completedAt = null;
        this.updatedAt = now;
    }

    public boolean isCancel() {
        return this.type == ClaimType.CANCEL;
    }

    public boolean isReturn() {
        return this.type == ClaimType.RETURN;
    }

    public boolean isPaymentRefund() {
        return this.type == ClaimType.PAYMENT_REFUND;
    }

    public boolean isRejected() {
        return this.status == ClaimStatus.REJECTED;
    }

    public boolean isFor(OrderItem orderItem) {
        return this.orderItem.getOrderItemId().equals(orderItem.getOrderItemId());
    }

    public AuctionDepositHandling findAuctionDepositHandling() {
        if (isCancel()) {
            return AuctionDepositHandling.FORFEIT;
        }
        if (isReturn()) {
            return AuctionDepositHandling.REFUND;
        }
        return null;
    }

    public boolean hasRequestedRefund() {
        return isPaymentRefund()
                || this.status == ClaimStatus.REFUND_PROCESSING
                || this.status == ClaimStatus.COMPLETED;
    }

    private void validatePaymentRefundRetryable() {
        if (!isPaymentRefund() || this.status != ClaimStatus.REJECTED) {
            throw new CustomException(ErrorCode.PAYMENT_REFUND_NOT_RETRYABLE);
        }
    }

    private void validateRefundProcessing() {
        if (this.status != ClaimStatus.REFUND_PROCESSING) {
            throw new IllegalStateException("환불 처리 중인 클레임만 환불을 끝낼 수 있습니다.");
        }
    }

    public void reject(ResponsibilityType responsibilityType, String rejectReason, LocalDateTime now) {
        if (responsibilityType != null) {
            this.responsibilityType = responsibilityType;
        }
        if (orderItem.isReturnRequested()) {
            orderItem.cancelReturn();
        }
        this.status = ClaimStatus.REJECTED;
        this.rejectReason = Objects.requireNonNull(rejectReason);
        this.completedAt = now;
        this.updatedAt = now;
    }
}
