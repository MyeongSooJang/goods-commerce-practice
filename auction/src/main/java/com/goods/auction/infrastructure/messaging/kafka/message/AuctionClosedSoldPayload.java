package com.goods.auction.infrastructure.messaging.kafka.message;


public record AuctionClosedSoldPayload(
        String auctionTitle,
        long finalPrice
) {}
