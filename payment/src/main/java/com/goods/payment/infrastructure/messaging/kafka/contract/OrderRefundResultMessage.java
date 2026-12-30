package com.goods.payment.infrastructure.messaging.kafka.contract;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record OrderRefundResultMessage(
        UUID eventId,
        UUID refundId,
        UUID orderId,
        UUID orderCancelRequestId,
        List<UUID> orderItemIds,
        long totalRefundAmount,
        OrderRefundResultStatus status,
        String reasonCode,
        Instant occurredAt
) {
}
