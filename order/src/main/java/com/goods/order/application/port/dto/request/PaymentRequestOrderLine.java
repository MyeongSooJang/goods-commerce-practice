package com.goods.order.application.port.dto.request;

import com.goods.order.domain.entity.OrderItem;

import java.math.BigDecimal;
import java.util.UUID;

public record PaymentRequestOrderLine(
        UUID orderItemId,
        UUID sellerId,
        BigDecimal unitPriceSnapshot,
        int quantity,
        BigDecimal lineTotalPrice
) {

    public static PaymentRequestOrderLine create(OrderItem orderItem) {
        return new PaymentRequestOrderLine(
                orderItem.getOrderItemId(),
                orderItem.getSellerId(),
                orderItem.getUnitPriceSnapshot(),
                orderItem.getQuantity(),
                orderItem.calculateTotalPrice()
        );
    }
}
