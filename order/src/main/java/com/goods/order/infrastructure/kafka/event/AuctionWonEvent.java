package com.goods.order.infrastructure.kafka.event;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record AuctionWonEvent(
        UUID productId,
        UUID sellerId,
        String auctionTitle,
        String thumbnailKey,
        BigDecimal finalPrice,
        BigDecimal orderPrice,
        LocalDateTime paymentDueAt
) {}
