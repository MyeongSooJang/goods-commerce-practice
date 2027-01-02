package com.goods.auction.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.auction.common.exception.CustomException;
import com.goods.auction.common.exception.ErrorCode;
import com.goods.auction.domain.enumtype.AuctionStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AuctionTest {

    private static final LocalDateTime STARTED_AT = LocalDateTime.of(2027, 1, 1, 12, 0);
    private static final LocalDateTime ENDED_AT = STARTED_AT.plusHours(1);

    private final UUID bidderId = UUID.randomUUID();

    private Auction ongoingAuction() {
        Auction auction = Auction.create(UUID.randomUUID(),
                                         "테스트 상품",
                                         "test/thumbnail.jpg",
                                         UUID.randomUUID(),
                                         new BigDecimal("10000"),
                                         new BigDecimal("1000"),
                                         STARTED_AT,
                                         ENDED_AT);
        auction.start();
        return auction;
    }

    @Test
    void 확인_중인_입찰이_있으면_다시_입찰할_수_없다() {
        Auction auction = ongoingAuction();

        assertThatThrownBy(() -> auction.validatePendingBid(bidderId, new BigDecimal("12000"), null, true, STARTED_AT))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.PENDING_BID_EXISTS);
    }

    @Test
    void 현재_최고_입찰자는_다시_입찰할_수_없다() {
        Auction auction = ongoingAuction();

        assertThatThrownBy(() -> auction.validatePendingBid(bidderId, new BigDecimal("12000"), bidderId, false, STARTED_AT))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.HIGHEST_BIDDER_CANNOT_REBID);
    }

    @Test
    void 확인_중인_입찰이_없으면_시작가로_첫_입찰을_할_수_있다() {
        Auction auction = ongoingAuction();

        assertThatCode(() -> auction.validatePendingBid(bidderId, new BigDecimal("10000"), null, false, STARTED_AT))
                .doesNotThrowAnyException();
    }

    @Test
    void 마감_시각_직전에_접수된_입찰은_인정한다() {
        Auction auction = ongoingAuction();

        assertThatCode(() -> auction.validatePendingBid(bidderId,
                                                        new BigDecimal("10000"),
                                                        null,
                                                        false,
                                                        ENDED_AT.minusNanos(1_000)))
                .doesNotThrowAnyException();
    }

    @Test
    void 마감_시각이_되면_마감_처리_전이라도_입찰을_받지_않는다() {
        Auction auction = ongoingAuction();

        assertThatThrownBy(() -> auction.validatePendingBid(bidderId,
                                                        new BigDecimal("10000"),
                                                        null,
                                                        false,
                                                        ENDED_AT))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.AUCTION_NOT_ONGOING);
    }

    @ParameterizedTest(name = "마감 {0}초 전 접수 → {1}초 연장")
    @CsvSource({"31, 0", "30, 10", "1, 10"})
    void 마감_30초_이내에_접수된_입찰이_확정되면_10초_연장한다(long receivedBeforeEnd, long extendedSeconds) {
        Auction auction = ongoingAuction();
        LocalDateTime receivedAt = ENDED_AT.minusSeconds(receivedBeforeEnd);

        auction.extendForConfirmedBid(receivedAt, receivedAt.plusNanos(1_000));

        assertThat(auction.getEndedAt()).isEqualTo(ENDED_AT.plusSeconds(extendedSeconds));
    }

    @ParameterizedTest(name = "마감 {0}초 전 접수")
    @CsvSource({"1", "600"})
    void 확인_중에_마감_시각이_지나면_확정된_때부터_10초_연장한다(long receivedBeforeEnd) {
        Auction auction = ongoingAuction();
        LocalDateTime confirmedAt = ENDED_AT.plusSeconds(3);

        auction.extendForConfirmedBid(ENDED_AT.minusSeconds(receivedBeforeEnd), confirmedAt);

        assertThat(auction.getEndedAt()).isEqualTo(confirmedAt.plusSeconds(10));
    }

    @ParameterizedTest(name = "마감 {0}초 뒤 → {1}")
    @CsvSource({"-1, false", "0, true", "1, true"})
    void 진행_중인_경매는_마감_시각부터_마감할_수_있다(long secondsAfterEnd, boolean closable) {
        assertThat(ongoingAuction().isClosableAt(ENDED_AT.plusSeconds(secondsAfterEnd))).isEqualTo(closable);
    }

    @Test
    void 이미_마감된_경매는_다시_마감할_수_없다() {
        Auction auction = ongoingAuction();
        auction.changeToFailed();

        assertThat(auction.isClosableAt(ENDED_AT)).isFalse();
    }

    @ParameterizedTest(name = "마감 {0}초 뒤 → {1}")
    @CsvSource({"60, false", "61, true"})
    void 마감이_1분을_넘게_미뤄지면_지연으로_본다(long secondsAfterEnd, boolean delayed) {
        assertThat(ongoingAuction().isCloseDelayedAt(ENDED_AT.plusSeconds(secondsAfterEnd))).isEqualTo(delayed);
    }

    @Test
    void 낙찰되면_결제_대기가_되고_결제_기한은_낙찰된_때부터_24시간이다() {
        Auction auction = ongoingAuction();

        auction.changeToPendingPayment(LocalDateTime.of(2027, 1, 1, 13, 0, 5));

        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.PENDING_PAYMENT);
        assertThat(auction.getPaymentDueAt()).isEqualTo(LocalDateTime.of(2027, 1, 2, 13, 0, 5));
    }

    @Test
    void 이미_낙찰된_경매는_결제_기한을_다시_정할_수_없다() {
        Auction auction = ongoingAuction();
        auction.changeToPendingPayment(ENDED_AT);

        assertThatThrownBy(() -> auction.changeToPendingPayment(ENDED_AT.plusHours(1)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(auction.getPaymentDueAt()).isEqualTo(ENDED_AT.plusHours(24));
    }
}
