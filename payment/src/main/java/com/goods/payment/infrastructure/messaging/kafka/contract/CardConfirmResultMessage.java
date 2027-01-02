package com.goods.payment.infrastructure.messaging.kafka.contract;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.UUID;

public record CardConfirmResultMessage(
        UUID eventId,
        UUID orderId,
        CardConfirmResultStatus status,
        @JsonProperty("fail_reason")
        String failReason,
        Instant approvedAt,
        Instant occurredAt
) {
}
