package com.goods.auction.infrastructure.messaging.kafka.message;

import java.util.UUID;

public record PaidOrderCancelRequestedMessage(
        UUID auctionId,
        UUID orderId,
        UUID buyerId
) {}
