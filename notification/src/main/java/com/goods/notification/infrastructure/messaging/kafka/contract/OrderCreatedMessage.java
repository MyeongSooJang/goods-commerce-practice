package com.goods.notification.infrastructure.messaging.kafka.contract;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderCreatedMessage(
        UUID eventId,
        String eventType,
        UUID orderId,
        UUID buyerId,
        Long totalPrice,
        Instant orderCreatedAt,
        Instant eventCreatedAt,
        List<OrderLine> orderLines
) {

    public record OrderLine(
            UUID orderItemId,
            UUID sellerId,
            Long unitPriceSnapshot,
            int quantity,
            Long lineTotalPrice
    ) {
    }
}
