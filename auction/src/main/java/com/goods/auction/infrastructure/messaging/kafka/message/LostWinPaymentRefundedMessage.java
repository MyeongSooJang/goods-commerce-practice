package com.goods.auction.infrastructure.messaging.kafka.message;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

public record LostWinPaymentRefundedMessage(
        UUID auctionId,
        Instant paidAt
) {

    public LocalDateTime findPaidAt() {
        return LocalDateTime.ofInstant(paidAt, ZoneId.systemDefault());
    }
}
