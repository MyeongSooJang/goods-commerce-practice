package com.goods.auction.infrastructure.messaging.kafka.message;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

public record OrderConfirmedMessage(
        UUID auctionId,
        UUID productId,
        Instant paidAt
) {

    public LocalDateTime findPaidAt(Instant occurredAt) {
        return LocalDateTime.ofInstant(paidAt == null ? occurredAt : paidAt, ZoneId.systemDefault());
    }
}
