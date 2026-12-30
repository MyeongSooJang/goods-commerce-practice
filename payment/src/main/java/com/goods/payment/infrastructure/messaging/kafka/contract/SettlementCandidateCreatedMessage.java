package com.goods.payment.infrastructure.messaging.kafka.contract;

import com.goods.payment.domain.enumtype.ConfirmationType;
import java.time.Instant;
import java.util.UUID;

public record SettlementCandidateCreatedMessage(
        UUID eventId,
        UUID orderId,
        UUID escrowId,
        UUID sellerMemberId,
        long grossAmount,
        Instant releasedAt,
        ConfirmationType confirmationType,
        Instant occurredAt
) {
}
