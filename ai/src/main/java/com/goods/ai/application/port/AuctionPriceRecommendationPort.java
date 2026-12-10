package com.goods.ai.application.port;

import com.goods.ai.application.dto.AuctionPriceRecommendationCommand;
import com.goods.ai.application.dto.AuctionPriceRecommendationResult;

/** 외부 AI에 경매 가격 추천을 요청한다. 실패하면 RuntimeException을 던지고, 호출한 쪽이 규칙 기반 결과로 대신한다. */
public interface AuctionPriceRecommendationPort {

    AuctionPriceRecommendationResult generate(
            AuctionPriceRecommendationCommand command,
            AuctionPriceRecommendationResult fallbackResult
    );
}
