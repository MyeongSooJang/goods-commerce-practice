package com.goods.order.infrastructure.kafka.event;

import com.goods.common.event.contract.EventEnvelope;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.OrderEventType;

import java.time.Instant;
import java.util.UUID;

public record LostWinPaymentRefundedEvent(
        UUID auctionId,
        Instant paidAt
) {

    public static EventEnvelope<LostWinPaymentRefundedEvent> envelopeOf(Order order, Instant paidAt) {
        return new EventEnvelope<>(
                UUID.randomUUID(),
                OrderEventType.ORDER_LOST_WIN_PAYMENT_REFUNDED.name(),
                "order-service",
                order.getOrderId(),
                order.getBuyerId(),
                Instant.now(),
                null,
                new LostWinPaymentRefundedEvent(order.getAuctionId(), paidAt)
        );
    }
}
