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
    private static final LocalDateTime WON_AT = ENDED_AT;
    private static final LocalDateTime PAYMENT_DUE_AT = WON_AT.plusHours(24);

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

    private Auction auctionInPendingPayment() {
        Auction auction = ongoingAuction();
        auction.changeToPendingPayment(WON_AT);
        return auction;
    }

    @ParameterizedTest(name = "기한 {0}초 뒤 → {1}")
    @CsvSource({"0, false", "59, false", "60, true", "61, true"})
    void 결제_기한에서_1분이_지나야_만료_처리한다(long secondsAfterDue, boolean expired) {
        assertThat(auctionInPendingPayment().isPaymentExpiredAt(PAYMENT_DUE_AT.plusSeconds(secondsAfterDue)))
                .isEqualTo(expired);
    }

    @Test
    void 결제가_완료된_경매는_기한이_지나도_만료되지_않는다() {
        Auction auction = auctionInPendingPayment();
        auction.complete();

        assertThat(auction.isPaymentExpiredAt(PAYMENT_DUE_AT.plusDays(1))).isFalse();
    }

    @ParameterizedTest(name = "기한 {0}초 전 → {1}")
    @CsvSource({"3601, false", "3600, true", "1, true", "0, false"})
    void 결제_기한_1시간_전부터_기한_전까지_알림_대상이다(long secondsBeforeDue, boolean remindable) {
        assertThat(auctionInPendingPayment().isPaymentReminderDueAt(PAYMENT_DUE_AT.minusSeconds(secondsBeforeDue)))
                .isEqualTo(remindable);
    }

    @Test
    void 이미_알린_낙찰은_다시_알리지_않는다() {
        Auction auction = auctionInPendingPayment();
        auction.markPaymentReminded(PAYMENT_DUE_AT.minusHours(1));

        assertThat(auction.isPaymentReminderDueAt(PAYMENT_DUE_AT.minusMinutes(30))).isFalse();
    }

    @Test
    void 승계하면_결제_기한을_24시간_새로_주고_다시_알림_대상이_된다() {
        Auction auction = auctionInPendingPayment();
        auction.markPaymentReminded(PAYMENT_DUE_AT.minusHours(1));
        LocalDateTime passedAt = PAYMENT_DUE_AT.plusMinutes(1);

        auction.passToRunnerUp(passedAt);

        assertThat(auction.getPaymentDueAt()).isEqualTo(passedAt.plusHours(24));
        assertThat(auction.isPaymentReminderDueAt(passedAt.plusHours(23))).isTrue();
    }

    @Test
    void 진행_중인_경매는_승계할_수_없다() {
        assertThatThrownBy(() -> ongoingAuction().passToRunnerUp(ENDED_AT))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.AUCTION_NOT_PENDING_PAYMENT);
    }

    private Auction waitingAuction(UUID sellerId) {
        return Auction.create(UUID.randomUUID(),
                              "테스트 상품",
                              "test/thumbnail.jpg",
                              sellerId,
                              new BigDecimal("10000"),
                              new BigDecimal("1000"),
                              STARTED_AT,
                              ENDED_AT);
    }

    @Test
    void 시작_1시간_전까지는_판매자가_경매를_취소할_수_있다() {
        UUID sellerId = UUID.randomUUID();
        Auction auction = waitingAuction(sellerId);

        auction.cancel(sellerId, STARTED_AT.minusHours(1));

        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.CANCELED);
    }

    @Test
    void 시작까지_1시간이_안_남으면_경매를_취소할_수_없다() {
        UUID sellerId = UUID.randomUUID();
        Auction auction = waitingAuction(sellerId);

        assertThatThrownBy(() -> auction.cancel(sellerId, STARTED_AT.minusHours(1).plusSeconds(1)))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.AUCTION_NOT_CANCELABLE);
        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.WAITING);
    }

    @Test
    void 판매자가_아니면_경매를_취소할_수_없다() {
        Auction auction = waitingAuction(UUID.randomUUID());

        assertThatThrownBy(() -> auction.cancel(UUID.randomUUID(), STARTED_AT.minusHours(2)))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.NOT_AUCTION_SELLER);
    }

    @Test
    void 이미_시작된_경매는_취소할_수_없다() {
        Auction auction = ongoingAuction();

        assertThatThrownBy(() -> auction.cancel(auction.getSellerId(), STARTED_AT.minusHours(2)))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.AUCTION_NOT_CANCELABLE);
    }
}
