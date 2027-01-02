package com.goods.order.domain.entity;

import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.enumtype.ClaimType;
import com.goods.order.domain.enumtype.OrderItemStatus;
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

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

@Getter
@Entity
@Table(name = "order_items", schema = "order_service")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrderItem {

    @Id
    @Column(name = "order_item_id", nullable = false, updatable = false)
    private UUID orderItemId;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @Column(name = "seller_id", nullable = false)
    private UUID sellerId;

    @Column(name = "product_name_snapshot", nullable = false, length = 255)
    private String productNameSnapshot;

    @Column(name = "unit_price_snapshot", nullable = false, precision = 19, scale = 2)
    private BigDecimal unitPriceSnapshot;

    @Column(name = "quantity", nullable = false)
    private Integer quantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "order_item_status", nullable = false, length = 30)
    private OrderItemStatus status;

    @Column(name = "thumbnail_key_snapshot", length = 255)
    private String thumbnailKeySnapshot;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    private OrderItem(
            UUID orderItemId,
            UUID productId,
            Order order,
            UUID sellerId,
            String productNameSnapshot,
            BigDecimal unitPriceSnapshot,
            Integer quantity,
            OrderItemStatus status,
            String thumbnailKeySnapshot,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        this.orderItemId = Objects.requireNonNull(orderItemId);
        this.productId = Objects.requireNonNull(productId);
        this.order = Objects.requireNonNull(order);
        this.sellerId = Objects.requireNonNull(sellerId);
        this.productNameSnapshot = Objects.requireNonNull(productNameSnapshot);
        this.unitPriceSnapshot = Objects.requireNonNull(unitPriceSnapshot);
        this.quantity = Objects.requireNonNull(quantity);
        this.status = Objects.requireNonNull(status);
        this.thumbnailKeySnapshot = thumbnailKeySnapshot;
        this.createdAt = Objects.requireNonNull(createdAt);
        this.updatedAt = Objects.requireNonNull(updatedAt);
    }

    public static OrderItem create(
            UUID productId,
            Order order,
            UUID sellerId,
            String productNameSnapshot,
            BigDecimal unitPriceSnapshot,
            Integer quantity,
            String thumbnailKeySnapshot
    ) {
        if (quantity == null || quantity <= 0) {
            throw new IllegalArgumentException("수량은 0개보다 많아야 합니다.");
        }

        if (unitPriceSnapshot == null || unitPriceSnapshot.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("가격이 0원보다 높아야 합니다.");
        }

        return new OrderItem(
                UUID.randomUUID(),
                productId,
                order,
                sellerId,
                productNameSnapshot,
                unitPriceSnapshot,
                quantity,
                OrderItemStatus.PENDING,
                thumbnailKeySnapshot,
                LocalDateTime.now(),
                LocalDateTime.now()
        );
    }

    public BigDecimal calculateTotalPrice() {
        return unitPriceSnapshot.multiply(BigDecimal.valueOf(quantity));
    }

    public void prepare() {
        if (this.status != OrderItemStatus.PENDING) {
            throw new IllegalStateException("상품 준비 중 전환은 주문 접수 상태에서만 가능합니다.");
        }
        this.status = OrderItemStatus.PREPARING;
        this.updatedAt = LocalDateTime.now();
    }

    public void startShip() {
        validateNotCanceled();
        if (this.status != OrderItemStatus.PREPARING) {
            throw new IllegalStateException("배송 시작은 상품 준비 중 상태에서만 가능합니다.");
        }
        this.status = OrderItemStatus.SHIPPING;
        this.updatedAt = LocalDateTime.now();
        this.order.markShipping();
    }

    public void deliver() {
        if (this.status != OrderItemStatus.SHIPPING) {
            throw new IllegalStateException("배송 완료는 배송 중 상태에서만 가능합니다.");
        }
        this.status = OrderItemStatus.DELIVERED;
        this.updatedAt = LocalDateTime.now();
        this.order.markDelivered();
    }

    public void complete() {
        if (this.status != OrderItemStatus.DELIVERED) {
            throw new CustomException(ErrorCode.ORDER_ITEM_CANNOT_CONFIRM);
        }
        this.status = OrderItemStatus.COMPLETED;
        this.updatedAt = LocalDateTime.now();
    }

    public Claim requestClaim(String reason, String detailReason, RequesterType requesterType) {
        if (canCancel()) {
            return createClaim(ClaimType.CANCEL, reason, detailReason, requesterType, requesterType.toResponsibility());
        }
        if (canReturn()) {
            requestReturn();
            return createClaim(ClaimType.RETURN, reason, detailReason, requesterType, null);
        }
        throw new CustomException(ErrorCode.ORDER_ITEM_NOT_CLAIMABLE);
    }

    private Claim createClaim(
            ClaimType type,
            String reason,
            String detailReason,
            RequesterType requesterType,
            ResponsibilityType responsibilityType
    ) {
        return Claim.create(
                this,
                this.sellerId,
                type,
                reason,
                detailReason,
                requesterType,
                responsibilityType
        );
    }

    public void requestReturn() {
        if (this.status != OrderItemStatus.DELIVERED) {
            throw new IllegalStateException("반품 신청은 배송 완료 상태에서만 가능합니다.");
        }
        this.status = OrderItemStatus.RETURN_REQUESTED;
        this.updatedAt = LocalDateTime.now();
    }

    public void cancelReturn() {
        if (this.status != OrderItemStatus.RETURN_REQUESTED) {
            throw new IllegalStateException("반품 신청 상태에서만 반품을 취소할 수 있습니다.");
        }
        this.status = OrderItemStatus.DELIVERED;
        this.updatedAt = LocalDateTime.now();
    }

    public void cancel(LocalDateTime now) {
        this.status = OrderItemStatus.CANCELED;
        this.updatedAt = now;
    }

    public void startCancel(LocalDateTime now) {
        if (!canCancel()) {
            throw new CustomException(ErrorCode.ORDER_ITEM_NOT_CLAIMABLE);
        }
        this.status = OrderItemStatus.CANCEL_PROCESSING;
        this.updatedAt = now;
    }

    public void completeCancel(LocalDateTime now) {
        validateCancelProcessing();
        this.status = OrderItemStatus.CANCELED;
        this.updatedAt = now;
    }

    public void failCancel(LocalDateTime now) {
        validateCancelProcessing();
        this.status = order.isPaid() ? OrderItemStatus.PREPARING : OrderItemStatus.PENDING;
        this.updatedAt = now;
    }

    private void validateNotCanceled() {
        if (this.status == OrderItemStatus.CANCEL_PROCESSING || this.status == OrderItemStatus.CANCELED) {
            throw new CustomException(ErrorCode.CANCELED_ITEM_NOT_SHIPPABLE);
        }
    }

    private void validateCancelProcessing() {
        if (this.status != OrderItemStatus.CANCEL_PROCESSING) {
            throw new IllegalStateException("취소 처리 중인 상품만 취소를 끝낼 수 있습니다.");
        }
    }

    public boolean canCancel() {
        return this.status == OrderItemStatus.PENDING
                || this.status == OrderItemStatus.PREPARING;
    }

    public boolean isCompleted() {
        return this.status == OrderItemStatus.COMPLETED;
    }

    public boolean isFinished() {
        return isCompleted() || this.status == OrderItemStatus.CANCELED;
    }

    public boolean isSoldBy(UUID sellerId) {
        return this.sellerId.equals(sellerId);
    }

    public boolean isReturnRequested() {
        return this.status == OrderItemStatus.RETURN_REQUESTED;
    }

    public boolean canReturn() {
        return this.status == OrderItemStatus.DELIVERED;
    }

    public void completeReturn(LocalDateTime now) {
        if (this.status != OrderItemStatus.RETURN_REQUESTED) {
            throw new IllegalStateException("반품 신청 상태에서만 반품을 완료할 수 있습니다.");
        }
        this.status = OrderItemStatus.CANCELED;
        this.updatedAt = now;
    }
}
