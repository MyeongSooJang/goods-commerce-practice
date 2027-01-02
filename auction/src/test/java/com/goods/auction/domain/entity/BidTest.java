package com.goods.auction.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.auction.common.exception.CustomException;
import com.goods.auction.common.exception.ErrorCode;
import com.goods.auction.domain.enumtype.BidStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BidTest {

    private static final LocalDateTime WON_AT = LocalDateTime.of(2027, 1, 1, 12, 0);
    private static final LocalDateTime PAYMENT_DUE_AT = WON_AT.plusHours(24);

    private Auction auction;

    @BeforeEach
    void setUp() {
        auction = Auction.create(UUID.randomUUID(),
                                 "테스트 상품",
                                 "test/thumbnail.jpg",
                                 UUID.randomUUID(),
                                 new BigDecimal("10000"),
                                 new BigDecimal("1000"),
                                 WON_AT.minusHours(1),
                                 WON_AT);
        auction.start();
        auction.changeToPendingPayment(WON_AT);
    }

    private Bid winningBid() {
        return Bid.place(auction, UUID.randomUUID(), new BigDecimal("100000"));
    }

    private Bid outbidBid() {
        Bid bid = Bid.place(auction, UUID.randomUUID(), new BigDecimal("95000"));
        bid.outbid();
        return bid;
    }

    private Bid inheritedBid() {
        Bid bid = outbidBid();
        bid.inherit();
        return bid;
    }

    @Test
    void 낙찰자는_보증금을_뺀_90퍼센트를_결제한다() {
        assertThat(winningBid().paymentAmount()).isEqualByComparingTo("90000");
    }

    @Test
    void 승계한_2위는_본인_입찰가_전액을_결제한다() {
        assertThat(inheritedBid().paymentAmount()).isEqualByComparingTo("95000");
    }

    @Test
    void 밀려나지_않은_입찰은_낙찰을_승계할_수_없다() {
        assertThatThrownBy(() -> winningBid().inherit()).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 낙찰자가_낙찰을_잃으면_보증금_몰수_대상이_된다() {
        Bid bid = winningBid();

        bid.loseWin();

        assertThat(bid.getStatus()).isEqualTo(BidStatus.FORFEITED);
        assertThat(bid.isForfeited()).isTrue();
    }

    @Test
    void 승계한_2위가_낙찰을_잃어도_몰수_대상이_아니다() {
        Bid bid = inheritedBid();

        bid.loseWin();

        assertThat(bid.getStatus()).isEqualTo(BidStatus.LAPSED);
        assertThat(bid.isForfeited()).isFalse();
    }

    @Test
    void 낙찰자가_아닌_입찰은_낙찰을_잃을_수_없다() {
        assertThatThrownBy(() -> outbidBid().loseWin())
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.NOT_AUCTION_WINNER);
    }

    @Test
    void 다른_회원은_낙찰자로_인정하지_않는다() {
        assertThatThrownBy(() -> winningBid().validateWinner(UUID.randomUUID()))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.NOT_AUCTION_WINNER);
    }

    @ParameterizedTest(name = "기한 {0}초 뒤 결제 → {1}")
    @CsvSource({"-1, true", "0, true", "1, false"})
    void 결제_기한까지_완료된_결제만_제때_한_결제다(long secondsAfterDue, boolean inTime) {
        assertThat(winningBid().isPaidInTime(PAYMENT_DUE_AT.plusSeconds(secondsAfterDue))).isEqualTo(inTime);
    }

    @Test
    void 승계로_기한이_새로_정해져도_낙찰을_잃은_사람은_본인의_기한으로_판단한다() {
        Bid bid = winningBid();
        bid.loseWin();
        auction.passToRunnerUp(PAYMENT_DUE_AT.plusMinutes(1));

        assertThat(bid.isPaidInTime(PAYMENT_DUE_AT)).isTrue();
        assertThat(bid.isPaidInTime(PAYMENT_DUE_AT.plusSeconds(1))).isFalse();
    }
}
