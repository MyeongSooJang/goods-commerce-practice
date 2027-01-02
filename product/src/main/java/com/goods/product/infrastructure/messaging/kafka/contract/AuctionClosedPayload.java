package com.goods.product.infrastructure.messaging.kafka.contract;

import java.util.UUID;

public record AuctionClosedPayload(
        UUID productId
) {
}
