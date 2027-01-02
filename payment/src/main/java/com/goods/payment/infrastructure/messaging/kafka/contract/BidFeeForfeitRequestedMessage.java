package com.goods.payment.infrastructure.messaging.kafka.contract;

import java.util.UUID;

public record BidFeeForfeitRequestedMessage(
        UUID bidId,
        UUID auctionId,
        UUID bidderId
) {}
