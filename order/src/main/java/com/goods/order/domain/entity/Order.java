package com.goods.order.domain.entity;

import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.enumtype.OrderItemStatus;
import com.goods.order.domain.enumtype.OrderStatus;
import com.goods.order.domain.enumtype.OrderType;
import com.goods.order.domain.enumtype.RequesterType;
import com.goods.order.domain.model.Claims;
import com.goods.order.domain.model.Money;
import com.goods.order.domain.model.MoneyConverter;
import com.goods.order.domain.model.OrderProduct;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Min;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
//변경감지
@Getter
@Entity
@Table(name = "orders", schema = "order_service")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Order {

    @Id
    @Column(name = "order_id", nullable = false, updatable = false)
    private UUID orderId;

    @Column(name = "order_number", nullable = false, updatable = false, unique = true, length = 14)
    private String orderNumber;

    @Column(name = "buyer_id", nullable = false)
    private UUID buyerId;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "total_price", nullable = false)
    private Money totalPrice;

    @Enumerated(EnumType.STRING)
    @Column(name = "order_status", nullable = false, length = 30)
    private OrderStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "order_type", nullable = false, length = 20)
    private OrderType orderType;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "delivered_at")
    private LocalDateTime deliveredAt;

    @Column(name = "address")
    private String address;

    @Column(name = "address_detail")
    private String addressDetail;

    @Column(name = "zip_code")
    private String zipCode;

    @Column(name = "receiver")
    private String receiver;

    @Column(name = "receiver_phone")
    private String receiverPhone;

    @Column(name = "representative_product_name", nullable = false)
    private String representativeProductName;

    @Column(name = "representative_thumbnail_key")
    private String representativeThumbnailKey;

    @Min(1)
    @Column(name = "item_count", nullable = false)
    private Integer itemCount;

    @Column(name = "auction_id")
    private UUID auctionId;

    @Column(name = "payment_due_at")
    private LocalDateTime paymentDueAt;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "auction_deposit_amount")
    private Money auctionDepositAmount;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL)
    private final List<OrderItem> items = new ArrayList<>();

    private Order(
            UUID orderId,
            String orderNumber,
            UUID buyerId,
            Money totalPrice,
            OrderStatus status,
            OrderType orderType,
            LocalDateTime createdAt,
            LocalDateTime updatedAt,
            String address,
            String addressDetail,
            String zipCode,
            String receiver,
            String receiverPhone,
            String representativeProductName,
            String representativeThumbnailKey,
            Integer itemCount,
            UUID auctionId,
            LocalDateTime paymentDueAt
    ) {
        this.orderId = Objects.requireNonNull(orderId);
        this.orderNumber = Objects.requireNonNull(orderNumber);
        this.buyerId = Objects.requireNonNull(buyerId);
        this.totalPrice = Objects.requireNonNull(totalPrice);
        this.status = Objects.requireNonNull(status);
        this.orderType = Objects.requireNonNull(orderType);
        this.createdAt = Objects.requireNonNull(createdAt);
        this.updatedAt = Objects.requireNonNull(updatedAt);
        this.address = address;
        this.addressDetail = addressDetail;
        this.zipCode = zipCode;
        this.receiver = receiver;
        this.receiverPhone = receiverPhone;
        this.representativeProductName = Objects.requireNonNull(representativeProductName);
        this.representativeThumbnailKey = representativeThumbnailKey;
        this.itemCount = Objects.requireNonNull(itemCount);
        this.auctionId = auctionId;
        this.paymentDueAt = paymentDueAt;
    }

    public static Order create(
            String orderNumber,
            UUID buyerId,
            String address,
            String addressDetail,
            String zipCode,
            String receiver,
            String receiverPhone,
            List<OrderProduct> products
    ) {
        products.forEach(OrderProduct::validateOrderable);
        OrderProduct representativeProduct = products.getFirst();
        Order order = new Order(
                UUID.randomUUID(),
                orderNumber,
                buyerId,
                Money.ZERO,
                OrderStatus.CREATED,
                OrderType.NORMAL,
                LocalDateTime.now(),
                LocalDateTime.now(),
                address,
                addressDetail,
                zipCode,
                receiver,
                receiverPhone,
                representativeProduct.name(),
                representativeProduct.thumbnailKey(),
                products.size(),
                null,
                null
        );
        products.forEach(order::addItem);
        return order;
    }

    public static Order createForAuction(
            String orderNumber,
            UUID auctionId,
            UUID buyerId,
            String representativeProductName,
            String representativeThumbnailKey,
            LocalDateTime paymentDueAt
    ) {
        return new Order(
                UUID.randomUUID(),
                orderNumber,
                buyerId,
                Money.ZERO,
                OrderStatus.CREATED,
                OrderType.AUCTION,
                LocalDateTime.now(),
                LocalDateTime.now(),
                null,
                null,
                null,
                null,
                null,
                representativeProductName,
                representativeThumbnailKey,
                1,
                Objects.requireNonNull(auctionId),
                paymentDueAt
        );
    }

    public void recordAuctionDeposit(Money finalPrice,
                                     Money orderPrice)
    {
        this.auctionDepositAmount = finalPrice == null
                ? null
                : finalPrice.minus(orderPrice);
    }

    public boolean hasForfeitableAuctionDeposit() {
        return isAuction() && !Money.ZERO.equals(this.auctionDepositAmount);
    }

    public void acceptWin(String address,
                          String addressDetail,
                          String zipCode,
                          String receiver,
                          String receiverPhone,
                          LocalDateTime now)
    {
        if (!isAuction()) {
            throw new CustomException(ErrorCode.ORDER_NOT_AWAITING_PAYMENT);
        }
        validatePayableAt(now);
        this.address = Objects.requireNonNull(address);
        this.addressDetail = Objects.requireNonNull(addressDetail);
        this.zipCode = Objects.requireNonNull(zipCode);
        this.receiver = Objects.requireNonNull(receiver);
        this.receiverPhone = Objects.requireNonNull(receiverPhone);
        this.updatedAt = now;
    }

    public void validatePayableAt(LocalDateTime now) {
        if (this.status != OrderStatus.CREATED) {
            throw new CustomException(ErrorCode.ORDER_NOT_AWAITING_PAYMENT);
        }
        if (isPaymentOverdueAt(now)) {
            throw new CustomException(ErrorCode.AUCTION_PAYMENT_OVERDUE);
        }
    }

    private boolean isPaymentOverdueAt(LocalDateTime now) {
        return this.paymentDueAt != null && now.isAfter(this.paymentDueAt);
    }

    private boolean isPaymentOverdueAt(Instant paidAt) {
        return isPaymentOverdueAt(LocalDateTime.ofInstant(paidAt, ZoneId.systemDefault()));
    }

    public boolean isAuction() {
        return this.orderType == OrderType.AUCTION;
    }

    private void addItem(OrderProduct product) {
        addItem(
                product.productId(),
                product.sellerId(),
                product.name(),
                product.price(),
                product.quantity(),
                product.thumbnailKey()
        );
    }

    public void addItem(
            UUID productId,
            UUID sellerId,
            String productName,
            Money unitPrice,
            Integer quantity,
            String thumbnailKeySnapshot
    ) {
        OrderItem orderItem = OrderItem.create(
                productId,
                this,
                sellerId,
                productName,
                unitPrice,
                quantity,
                thumbnailKeySnapshot);
        this.items.add(orderItem);
        this.totalPrice = this.totalPrice.plus(orderItem.calculateTotalPrice());
    }

    public boolean cancelByPaymentFailure(LocalDateTime now) {
        if (isAuction()) {
            return false;
        }
        return cancelUnpaid(now);
    }

    public boolean cancelByLostWin(LocalDateTime now) {
        return cancelUnpaid(now);
    }

    private boolean cancelUnpaid(LocalDateTime now) {
        if (this.status != OrderStatus.CREATED) {
            return false;
        }
        cancelAllItems(now);
        return true;
    }

    public Claims cancelPaidByLostWin(Claims previousClaims,
                                      UUID refundRequestId,
                                      LocalDateTime now)
    {
        if (this.status != OrderStatus.CONFIRMED || previousClaims.hasRequestedRefund()) {
            return new Claims(List.of());
        }
        cancelAllItems(now);
        return createPaymentRefunds(refundRequestId, now);
    }

    private void cancelAllItems(LocalDateTime now) {
        this.items.forEach(item -> item.cancel(now));
        this.status = OrderStatus.CANCELED;
        this.updatedAt = now;
    }

    public boolean isShippingStarted() {
        return isFlowState(this.status);
    }

    public boolean isLostWinPaidInTime(Instant approvedAt) {
        return isAuction()
                && this.status == OrderStatus.CANCELED
                && approvedAt != null
                && !isPaymentOverdueAt(approvedAt);
    }

    public void updateStatusAfterCancel(LocalDateTime now) {
        this.updatedAt = now;
        boolean allCanceled = this.items.stream()
                .allMatch(item -> item.getStatus() == OrderItemStatus.CANCELED);
        if (allCanceled) {
            this.status = OrderStatus.CANCELED;
            return;
        }
        if (isFlowState(this.status)) {
            recomputeFlowStatus();
            return;
        }
        this.status = OrderStatus.PARTIAL_CANCELED;
    }

    public boolean isPaid() {
        return this.status != OrderStatus.CREATED && this.status != OrderStatus.CANCELED;
    }

    private boolean isFlowState(OrderStatus status) {
        return status == OrderStatus.SHIPPING
                || status == OrderStatus.PARTIAL_SHIPPING
                || status == OrderStatus.DELIVERED
                || status == OrderStatus.COMPLETED;
    }

    private void recomputeFlowStatus() {
        List<OrderItem> active = this.items.stream()
                .filter(item -> item.getStatus() != OrderItemStatus.CANCELED)
                .toList();
        if (active.isEmpty()) {
            return;
        }

        boolean allCompleted = active.stream()
                .allMatch(item -> item.getStatus() == OrderItemStatus.COMPLETED);
        if (allCompleted) {
            this.status = OrderStatus.COMPLETED;
            return;
        }

        boolean allDelivered = active.stream()
                .allMatch(item -> item.getStatus() == OrderItemStatus.DELIVERED
                        || item.getStatus() == OrderItemStatus.RETURN_REQUESTED
                        || item.getStatus() == OrderItemStatus.COMPLETED);
        if (allDelivered) {
            this.status = OrderStatus.DELIVERED;
            if (this.deliveredAt == null) {
                this.deliveredAt = LocalDateTime.now();
            }
            return;
        }

        boolean allShipping = active.stream()
                .allMatch(item -> item.getStatus() == OrderItemStatus.SHIPPING);
        this.status = allShipping ? OrderStatus.SHIPPING : OrderStatus.PARTIAL_SHIPPING;
    }

    public List<Delivery> prepareDeliveries() {
        return this.items.stream()
                .map(this::prepareDelivery)
                .toList();
    }

    private Delivery prepareDelivery(OrderItem orderItem) {
        orderItem.prepare();
        return Delivery.create(orderItem.getSellerId(), this.buyerId, orderItem);
    }

    public void markShipping() {
        boolean allShipping = this.items.stream()
                .filter(item -> item.getStatus() != OrderItemStatus.CANCELED)
                .allMatch(item -> item.getStatus() == OrderItemStatus.SHIPPING);

        this.status = allShipping ? OrderStatus.SHIPPING : OrderStatus.PARTIAL_SHIPPING;
        this.updatedAt = LocalDateTime.now();
    }

    public void markDelivered() {
        boolean allDelivered = this.items.stream()
                .filter(item -> item.getStatus() != OrderItemStatus.CANCELED)
                .allMatch(item -> item.getStatus() == OrderItemStatus.DELIVERED
                        || item.getStatus() == OrderItemStatus.RETURN_REQUESTED
                        || item.getStatus() == OrderItemStatus.COMPLETED);

        if (allDelivered) {
            this.status = OrderStatus.DELIVERED;
            this.deliveredAt = LocalDateTime.now();
        } else {
            this.status = OrderStatus.PARTIAL_SHIPPING;
        }
        this.updatedAt = LocalDateTime.now();
    }

    public void validatePaymentAmount(Money amount) {
        if (!hasTotalPrice(amount)) {
            throw new CustomException(ErrorCode.INVALID_PAYMENT_AMOUNT);
        }
    }

    public boolean hasTotalPrice(Money amount) {
        return this.totalPrice.equals(amount);
    }

    public boolean hasItemCount(int count) {
        return this.itemCount == count;
    }

    public Claim requestClaim(
            UUID memberId,
            UUID orderItemId,
            String reason,
            String detailReason,
            RequesterType requesterType
    ) {
        validateBuyer(memberId);
        return findItem(orderItemId).requestClaim(reason, detailReason, requesterType);
    }

    private void validateBuyer(UUID memberId) {
        if (!this.buyerId.equals(memberId)) {
            throw new CustomException(ErrorCode.ORDER_FORBIDDEN);
        }
    }

    private OrderItem findItem(UUID orderItemId) {
        return this.items.stream()
                .filter(item -> item.getOrderItemId().equals(orderItemId))
                .findFirst()
                .orElseThrow(() -> new CustomException(ErrorCode.ORDER_ITEM_NOT_FOUND));
    }

    public List<UUID> findSettledSellerIds(List<OrderItem> finishedItems) {
        return finishedItems.stream()
                .map(OrderItem::getSellerId)
                .distinct()
                .filter(this::isSettled)
                .toList();
    }

    private boolean isSettled(UUID sellerId) {
        List<OrderItem> sellerItems = this.items.stream()
                .filter(item -> item.isSoldBy(sellerId))
                .toList();
        return sellerItems.stream().allMatch(OrderItem::isFinished)
                && sellerItems.stream().anyMatch(OrderItem::isCompleted);
    }

    public boolean isCompleted() {
        return this.status == OrderStatus.COMPLETED;
    }

    public List<UUID> completeItem(UUID orderItemId) {
        OrderItem orderItem = findItem(orderItemId);
        orderItem.complete();
        completeIfAllItemsCompleted();
        return findSettledSellerIds(List.of(orderItem));
    }

    public List<UUID> complete() {
        if (this.status != OrderStatus.DELIVERED) {
            throw new CustomException(ErrorCode.ORDER_CANNOT_CONFIRM);
        }
        List<OrderItem> confirmableItems = this.items.stream()
                .filter(item -> !item.isFinished())
                .filter(item -> !item.isReturnRequested())
                .toList();
        confirmableItems.forEach(OrderItem::complete);

        if (this.items.stream().allMatch(OrderItem::isFinished)) {
            this.status = OrderStatus.COMPLETED;
        }
        this.updatedAt = LocalDateTime.now();
        return findSettledSellerIds(confirmableItems);
    }

    private void completeIfAllItemsCompleted() {
        boolean allCompleted = this.items.stream()
                .filter(item -> item.getStatus() != OrderItemStatus.CANCELED)
                .allMatch(item -> item.getStatus() == OrderItemStatus.COMPLETED);

        if (allCompleted) {
            this.status = OrderStatus.COMPLETED;
            this.updatedAt = LocalDateTime.now();
        }
    }

    public boolean confirm() {
        if (this.status != OrderStatus.CREATED) {
            return false;
        }

        this.status = OrderStatus.CONFIRMED;
        this.updatedAt = LocalDateTime.now();
        return true;
    }

    public boolean confirmPaidAt(Instant paidAt) {
        if (isPaymentOverdueAt(paidAt)) {
            return false;
        }
        return confirm();
    }

    public Claims refundUnacceptedPayment(Claims previousClaims,
                                          UUID refundRequestId,
                                          Instant paidAt,
                                          LocalDateTime now)
    {
        if (isPaymentOverdueAt(paidAt)) {
            cancelUnpaid(now);
        }
        if (this.status != OrderStatus.CANCELED || previousClaims.hasRequestedRefund()) {
            return new Claims(List.of());
        }
        return createPaymentRefunds(refundRequestId, now);
    }

    private Claims createPaymentRefunds(UUID refundRequestId, LocalDateTime now) {
        return new Claims(this.items.stream()
                .map(item -> Claim.createPaymentRefund(item, refundRequestId, now))
                .toList());
    }
}
