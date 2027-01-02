package com.goods.notification.infrastructure.messaging.kafka.contract;


public record AuctionWonPayload(
        String auctionTitle,
        Long finalPrice
) {
}
