package com.goods.order.application.dto;

import com.goods.order.domain.entity.Claim;
import com.goods.order.domain.entity.OrderItem;
import com.goods.order.domain.entity.ReturnRequest;
import com.goods.order.domain.enumtype.ResponsibilityType;
import com.goods.order.domain.enumtype.ReturnRequestStatus;

import java.time.LocalDateTime;
import java.util.UUID;

public record ReturnRequestListItemResult(
        UUID returnRequestId,
        UUID orderId,
        UUID orderItemId,
        UUID buyerId,
        String receiver,
        String productName,
        String thumbnailKey,
        Integer quantity,
        long refundableAmount,
        String reason,
        String detailReason,
        LocalDateTime requestedAt,
        LocalDateTime receivedAt,
        ReturnRequestStatus status,
        LocalDateTime processedAt,
        ResponsibilityType responsibilityType,
        Long refundedAmount,
        String rejectReason
) {

    public static ReturnRequestListItemResult from(ReturnRequest returnRequest) {
        OrderItem item = returnRequest.getOrderItem();
        Claim claim = returnRequest.getClaim();
        long refundable = item.calculateTotalPrice().amount();

        boolean isCompleted = returnRequest.getStatus() == ReturnRequestStatus.COMPLETED;
        boolean isFailed = returnRequest.getStatus() == ReturnRequestStatus.FAILED;

        return new ReturnRequestListItemResult(
                returnRequest.getReturnRequestId(),
                item.getOrder().getOrderId(),
                item.getOrderItemId(),
                item.getOrder().getBuyerId(),
                item.getOrder().getReceiver(),
                item.getProductNameSnapshot(),
                item.getThumbnailKeySnapshot(),
                item.getQuantity(),
                refundable,
                claim.getReason(),
                claim.getDetailReason(),
                claim.getRequestedAt(),
                returnRequest.getReceivedAt(),
                returnRequest.getStatus(),
                isCompleted || isFailed ? returnRequest.getUpdatedAt() : null,
                isCompleted ? claim.getResponsibilityType() : null,
                isCompleted ? refundable : null,
                isFailed ? returnRequest.getFailReason() : null
        );
    }
}
