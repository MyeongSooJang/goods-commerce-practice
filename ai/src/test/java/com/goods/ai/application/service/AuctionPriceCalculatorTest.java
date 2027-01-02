package com.goods.ai.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.goods.ai.application.dto.AuctionPriceRecommendationCommand;
import com.goods.ai.domain.model.Money;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AuctionPriceCalculatorTest {

    private final AuctionPriceCalculator calculator = new AuctionPriceCalculator();

    @ParameterizedTest
    @CsvSource({"0, 105000", "9, 105000", "10, 106000", "50, 110000", "100, 110000"})
    void 추천가는_입찰_10회마다_1퍼센트씩_최대_5퍼센트를_더_올린다(int bidCount, long expected) {
        assertThat(calculator.calculateRecommendedBidPrice(command(100_000, 101_000, bidCount, 0)))
                .isEqualTo(new Money(expected));
    }

    @ParameterizedTest
    @CsvSource({"1799, 105000", "1800, 106000", "3599, 106000", "3600, 108000"})
    void 예상_낙찰가는_남은_시간이_길수록_더_올린다(long remainingSeconds, long expected) {
        assertThat(calculator.calculateExpectedFinalPrice(command(100_000, 101_000, 0, remainingSeconds)))
                .isEqualTo(new Money(expected));
    }

    @Test
    void 올린_가격이_다음_최소_입찰가보다_낮으면_최소_입찰가를_추천한다() {
        assertThat(calculator.calculateRecommendedBidPrice(command(100_000, 120_000, 0, 0)))
                .isEqualTo(new Money(120_000));
    }

    @Test
    void 추천가는_입찰_단위에_맞춰_올린다() {
        assertThat(calculator.calculateRecommendedBidPrice(command(72_000, 73_000, 0, 0)))
                .isEqualTo(new Money(76_000));
    }

    private AuctionPriceRecommendationCommand command(long currentBidPrice,
                                                      long nextMinimumBidPrice,
                                                      int bidCount,
                                                      long remainingSeconds)
    {
        return new AuctionPriceRecommendationCommand(UUID.randomUUID(),
                                                     UUID.randomUUID(),
                                                     "경매 상품",
                                                     currentBidPrice,
                                                     1_000,
                                                     1_000,
                                                     nextMinimumBidPrice,
                                                     bidCount,
                                                     remainingSeconds,
                                                     "ACTIVE",
                                                     true);
    }
}
