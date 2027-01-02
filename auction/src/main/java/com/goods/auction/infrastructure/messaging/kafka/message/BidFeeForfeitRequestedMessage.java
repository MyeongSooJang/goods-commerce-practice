package com.goods.auction.infrastructure.messaging.kafka.message;

import java.util.UUID;

public record BidFeeForfeitRequestedMessage(
        UUID bidId,
        UUID auctionId,
        UUID bidderId
) {}
