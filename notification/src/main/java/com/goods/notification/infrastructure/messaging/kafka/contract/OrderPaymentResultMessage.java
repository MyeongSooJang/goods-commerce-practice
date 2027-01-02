package com.goods.notification.infrastructure.messaging.kafka.contract;

import java.time.Instant;
import java.util.UUID;

public record OrderPaymentResultMessage(
        UUID eventId,
        UUID orderId,
        UUID buyerMemberId,
        Long amount,
        OrderPaymentResultStatus status,
        OrderPaymentFailureReason reasonCode,
        Instant occurredAt
) {
}
