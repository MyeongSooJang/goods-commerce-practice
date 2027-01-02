package com.goods.auction.infrastructure.messaging.kafka.message;

import java.time.LocalDateTime;
import java.util.UUID;

public record AuctionWonPayload(
        String auctionTitle,
        String thumbnailKey,
        long finalPrice,
        UUID productId,
        UUID sellerId,
        long orderPrice,
        LocalDateTime paymentDueAt
) {}
