package com.goods.order.application.dto;

import com.goods.order.domain.entity.Order;
import com.goods.order.domain.entity.OrderItem;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;

public record PaymentValidationResult(
        BigDecimal totalAmount,
        List<OrderLine> items
) {
    public static PaymentValidationResult from(Order order) {
        return new PaymentValidationResult(
                order.getTotalPrice().setScale(0, RoundingMode.HALF_UP),
                order.getItems().stream()
                        .map(OrderLine::from)
                        .toList()
        );
    }

    record OrderLine(
            UUID orderItemId,
            UUID sellerId,
            BigDecimal lineAmount
    ) {
        static OrderLine from(OrderItem item) {
            return new OrderLine(
                    item.getOrderItemId(),
                    item.getSellerId(),
                    item.getTotalPrice(item.getUnitPriceSnapshot(), item.getQuantity()).setScale(0, RoundingMode.HALF_UP)
            );
        }
    }
}
