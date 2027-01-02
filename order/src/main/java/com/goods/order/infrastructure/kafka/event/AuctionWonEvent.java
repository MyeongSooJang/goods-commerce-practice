package com.goods.order.infrastructure.kafka.event;

import java.time.LocalDateTime;
import java.util.UUID;

public record AuctionWonEvent(
        UUID productId,
        UUID sellerId,
        String auctionTitle,
        String thumbnailKey,
        Long finalPrice,
        Long orderPrice,
        LocalDateTime paymentDueAt
) {}
