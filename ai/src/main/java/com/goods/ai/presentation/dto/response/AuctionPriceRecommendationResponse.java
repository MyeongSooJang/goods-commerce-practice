package com.goods.ai.presentation.dto.response;

import com.goods.ai.application.dto.AuctionPriceRecommendationResult;

public record AuctionPriceRecommendationResponse(
        long expectedFinalPrice,
        long recommendedBidPrice,
        String priceReason,
        String notes
) {

    public static AuctionPriceRecommendationResponse from(AuctionPriceRecommendationResult result) {
        return new AuctionPriceRecommendationResponse(
                result.expectedFinalPrice(),
                result.recommendedBidPrice(),
                result.priceReason(),
                result.notes()
        );
    }
}

