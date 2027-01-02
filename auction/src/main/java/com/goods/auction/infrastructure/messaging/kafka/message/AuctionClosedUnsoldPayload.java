package com.goods.auction.infrastructure.messaging.kafka.message;

import java.util.UUID;

public record AuctionClosedUnsoldPayload(
        String auctionTitle,
        UUID productId
) {}
