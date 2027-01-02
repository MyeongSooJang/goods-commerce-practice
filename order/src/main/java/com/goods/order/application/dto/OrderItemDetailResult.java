package com.goods.order.application.dto;

import com.goods.order.domain.entity.OrderItem;
import com.goods.order.domain.enumtype.OrderItemStatus;

import java.math.BigDecimal;
import java.util.UUID;

public record OrderItemDetailResult(
        UUID orderItemId,
        UUID productId,
        String productName,
        BigDecimal unitPrice,
        Integer quantity,
        OrderItemStatus status,
        String thumbnailKey,
        UUID deliveryId,
        String returnRejectReason
) {
    public static OrderItemDetailResult create(OrderItem item,
                                               UUID deliveryId,
                                               String returnRejectReason,
                                               String s3BaseUrl)
    {
        String thumbnailKey = item.getThumbnailKeySnapshot();
        String thumbnailUrl = (thumbnailKey != null && !thumbnailKey.isBlank())
                ? s3BaseUrl + "/" + thumbnailKey
                : null;
        return new OrderItemDetailResult(
                item.getOrderItemId(),
                item.getProductId(),
                item.getProductNameSnapshot(),
                item.getUnitPriceSnapshot(),
                item.getQuantity(),
                item.getStatus(),
                thumbnailUrl,
                deliveryId,
                returnRejectReason
        );
    }
}
