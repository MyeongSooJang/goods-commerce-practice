package com.goods.order.application.port.dto.request;

import com.goods.order.domain.entity.Order;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PaymentRequest(
        UUID orderId,
        UUID buyerId,
        BigDecimal totalPrice,
        Instant requestedAt,
        List<PaymentRequestOrderLine> paymentRequestOrderLines
) {

    public static PaymentRequest create(Order order, Instant requestedAt) {
        List<PaymentRequestOrderLine> orderLines = order.getItems().stream()
                .map(PaymentRequestOrderLine::create)
                .toList();
        return new PaymentRequest(
                order.getOrderId(),
                order.getBuyerId(),
                order.getTotalPrice(),
                requestedAt,
                orderLines
        );
    }
}
