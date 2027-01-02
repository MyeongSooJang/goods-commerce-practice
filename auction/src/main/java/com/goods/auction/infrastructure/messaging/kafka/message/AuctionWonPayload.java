package com.goods.auction.infrastructure.messaging.kafka.message;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record AuctionWonPayload(
        String auctionTitle,
        String thumbnailKey,
        BigDecimal finalPrice,
        UUID productId,
        UUID sellerId,
        BigDecimal orderPrice,
        LocalDateTime paymentDueAt
) {}
