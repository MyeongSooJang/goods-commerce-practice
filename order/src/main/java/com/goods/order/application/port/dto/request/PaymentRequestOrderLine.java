package com.goods.order.application.port.dto.request;

import com.goods.order.domain.entity.OrderItem;

import java.util.UUID;

public record PaymentRequestOrderLine(
        UUID orderItemId,
        UUID sellerId,
        long unitPriceSnapshot,
        int quantity,
        long lineTotalPrice
) {

    public static PaymentRequestOrderLine create(OrderItem orderItem) {
        return new PaymentRequestOrderLine(
                orderItem.getOrderItemId(),
                orderItem.getSellerId(),
                orderItem.getUnitPriceSnapshot().amount(),
                orderItem.getQuantity(),
                orderItem.calculateTotalPrice().amount()
        );
    }
}
