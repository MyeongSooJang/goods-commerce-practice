package com.goods.ai.application.dto;

import java.util.UUID;

public record AuctionPriceRecommendationCommand(
        UUID auctionId,
        UUID productId,
        String productName,
        long currentBidPrice,
        long startPrice,
        long bidUnit,
        long nextMinimumBidPrice,
        Integer bidCount,
        Long remainingSeconds,
        String auctionStatus,
        Boolean hasBid
) {
}

