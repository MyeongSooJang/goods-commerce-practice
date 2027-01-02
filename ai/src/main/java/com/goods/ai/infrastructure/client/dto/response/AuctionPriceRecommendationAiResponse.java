package com.goods.ai.infrastructure.client.dto.response;


public record AuctionPriceRecommendationAiResponse(
        Long expectedFinalPrice,
        Long recommendedBidPrice,
        String priceReason
) {
}

