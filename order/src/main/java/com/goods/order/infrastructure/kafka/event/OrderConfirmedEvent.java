package com.goods.order.infrastructure.kafka.event;

import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.OrderEventType;
import com.goods.common.event.contract.EventEnvelope;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrderConfirmedEvent(
        BigDecimal totalPrice,
        UUID auctionId,
        Instant paidAt
) {
    public static EventEnvelope<OrderConfirmedEvent> envelopeOf(Order order, Instant paidAt) {
        OrderConfirmedEvent payload = new OrderConfirmedEvent(order.getTotalPrice(), order.getAuctionId(), paidAt);
        return new EventEnvelope<>(
                UUID.randomUUID(),
                OrderEventType.ORDER_CONFIRMED.name(),
                "order-service",
                order.getOrderId(),
                order.getBuyerId(),
                Instant.now(),
                null,
                payload
        );
    }
}
