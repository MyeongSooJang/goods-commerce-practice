package com.goods.ai.application.service;

import com.goods.ai.application.dto.AuctionPriceRecommendationCommand;
import com.goods.ai.domain.model.Money;
import org.springframework.stereotype.Component;

/**
 * 경매 가격 추천을 위한 규칙 기반 가격 계산기.
 * 필수 입력(currentBidPrice, startPrice)과 선택 입력(bidCount, remainingSeconds)을 조합하여
 * 추천 입찰가와 예상 형성 가격을 산출한다.
 */
@Component
public class AuctionPriceCalculator {

    private static final int BASE_PERCENT = 5;
    private static final int MAX_BID_BONUS_PERCENT = 5;
    private static final long LONG_REMAINING_THRESHOLD_SECONDS = 3600L;
    private static final long SHORT_REMAINING_THRESHOLD_SECONDS = 1800L;
    private static final int LONG_REMAINING_BONUS_PERCENT = 3;
    private static final int SHORT_REMAINING_BONUS_PERCENT = 1;

    /**
     * 현재 시점 기준 추천 입찰가를 계산한다.
     * 기본 상승률 + 입찰 경쟁 보정을 반영한다.
     */
    public Money calculateRecommendedBidPrice(AuctionPriceRecommendationCommand command) {
        return raisePrice(command, BASE_PERCENT + resolveBidBonusPercent(command.bidCount()));
    }

    /**
     * 예상 최종 형성 가격을 계산한다.
     * 기본 상승률 + 입찰 경쟁 보정 + 남은 시간 보정을 반영한다.
     */
    public Money calculateExpectedFinalPrice(AuctionPriceRecommendationCommand command) {
        return raisePrice(command,
                          BASE_PERCENT
                                  + resolveBidBonusPercent(command.bidCount())
                                  + resolveTimeBonusPercent(command.remainingSeconds()));
    }

    private Money raisePrice(AuctionPriceRecommendationCommand command,
                             int percent)
    {
        return new Money(command.currentBidPrice())
                .raiseByPercent(percent)
                .max(new Money(command.nextMinimumBidPrice()))
                .roundUpTo(new Money(command.bidUnit()));
    }

    private int resolveBidBonusPercent(Integer bidCount) {
        if (bidCount == null || bidCount <= 0) {
            return 0;
        }
        return Math.min(bidCount / 10, MAX_BID_BONUS_PERCENT);
    }

    private int resolveTimeBonusPercent(Long remainingSeconds) {
        if (remainingSeconds == null) {
            return 0;
        }
        if (remainingSeconds >= LONG_REMAINING_THRESHOLD_SECONDS) {
            return LONG_REMAINING_BONUS_PERCENT;
        }
        if (remainingSeconds >= SHORT_REMAINING_THRESHOLD_SECONDS) {
            return SHORT_REMAINING_BONUS_PERCENT;
        }
        return 0;
    }
}
