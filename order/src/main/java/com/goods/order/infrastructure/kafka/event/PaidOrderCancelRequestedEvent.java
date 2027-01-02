package com.goods.order.infrastructure.kafka.event;

import java.util.UUID;

public record PaidOrderCancelRequestedEvent(
        UUID auctionId,
        UUID orderId,
        UUID buyerId
) {
}
