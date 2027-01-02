package com.goods.auction.application.event;

import java.time.LocalDateTime;
import java.util.UUID;

public record BidPlacedEvent(
        UUID auctionId,
        UUID bidderId,
        long bidPrice,
        LocalDateTime endAt
) {
}
