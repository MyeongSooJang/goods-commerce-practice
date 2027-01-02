package com.goods.ai.application.dto;


public record AuctionPriceRecommendationResult(
        long expectedFinalPrice,
        long recommendedBidPrice,
        String priceReason,
        String notes
) {
}

