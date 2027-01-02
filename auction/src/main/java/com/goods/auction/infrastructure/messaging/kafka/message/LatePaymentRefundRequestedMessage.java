package com.goods.auction.infrastructure.messaging.kafka.message;

import java.util.UUID;

public record LatePaymentRefundRequestedMessage(
        UUID auctionId,
        UUID orderId,
        UUID buyerId
) {}
