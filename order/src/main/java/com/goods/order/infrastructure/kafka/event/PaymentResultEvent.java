package com.goods.order.infrastructure.kafka.event;

import java.time.Instant;
import java.util.UUID;

public record PaymentResultEvent(
        UUID orderId,
        String status,
        String failReason,
        Instant approvedAt
) {
}
