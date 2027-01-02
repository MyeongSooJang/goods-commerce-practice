package com.goods.product.infrastructure.messaging.kafka.contract;

import java.util.UUID;

public record AuctionWonPayload(
        String auctionTitle,
        Long finalPrice,
        UUID productId,
        Long orderPrice
) {}
