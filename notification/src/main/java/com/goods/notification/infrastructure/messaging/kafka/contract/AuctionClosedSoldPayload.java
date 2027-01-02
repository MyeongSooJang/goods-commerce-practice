package com.goods.notification.infrastructure.messaging.kafka.contract;


public record AuctionClosedSoldPayload(
        String auctionTitle,
        Long finalPrice
) {
}
