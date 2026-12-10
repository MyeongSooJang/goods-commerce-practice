package com.goods.auction.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.entity.Bid;
import com.goods.auction.domain.enumtype.BidStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("BidConfirmationLedger 테스트")
class BidConfirmationLedgerTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 1, 12, 0, 0);

    private Auction auctionClosingAt(LocalDateTime closeAt) {
        return Auction.create(UUID.randomUUID(), "상품", "thumb.jpg", UUID.randomUUID(),
                BigDecimal.valueOf(50_000), BigDecimal.valueOf(1_000), NOW.minusHours(1), closeAt);
    }

    private Bid pendingBid(Auction auction, long price) {
        return Bid.placePending(auction, UUID.randomUUID(), BigDecimal.valueOf(price));
    }

    @Test
    @DisplayName("더 높은 입찰은 ACTIVE가 되고 직전 ACTIVE는 OUTBID가 된다")
    void apply_higherBid_confirmsAndOutbidsPrevious() {
        Auction auction = auctionClosingAt(NOW.plusDays(1));
        BidConfirmationLedger ledger = BidConfirmationLedger.open(auction, null);
        Bid first = pendingBid(auction, 50_000);
        Bid second = pendingBid(auction, 52_000);

        ledger.apply(first, NOW);
        ledger.apply(second, NOW);

        assertThat(first.getStatus()).isEqualTo(BidStatus.OUTBID);
        assertThat(second.getStatus()).isEqualTo(BidStatus.ACTIVE);
        assertThat(auction.getCurrentHighestPrice()).isEqualByComparingTo("52000");
        assertThat(ledger.outbidBids()).containsExactly(first);
        assertThat(ledger.confirmations()).extracting(BidConfirmationLedger.Confirmation::bid)
                .containsExactly(first, second);
    }

    @Test
    @DisplayName("현재 최고가 이하인 입찰은 CANCELED가 되고 환불 대상에 들어간다")
    void apply_notHigherBid_cancels() {
        Auction auction = auctionClosingAt(NOW.plusDays(1));
        BidConfirmationLedger ledger = BidConfirmationLedger.open(auction, null);
        Bid first = pendingBid(auction, 52_000);
        Bid samePrice = pendingBid(auction, 52_000);

        ledger.apply(first, NOW);
        ledger.apply(samePrice, NOW);

        assertThat(samePrice.getStatus()).isEqualTo(BidStatus.CANCELED);
        assertThat(first.getStatus()).isEqualTo(BidStatus.ACTIVE);
        assertThat(ledger.canceledBids()).containsExactly(samePrice);
    }

    @Test
    @DisplayName("PENDING이 아닌 입찰(중복 결과)은 아무것도 바꾸지 않고 건너뛴다")
    void apply_notPending_isSkipped() {
        Auction auction = auctionClosingAt(NOW.plusDays(1));
        BidConfirmationLedger ledger = BidConfirmationLedger.open(auction, null);
        Bid bid = pendingBid(auction, 52_000);
        ledger.apply(bid, NOW);

        ledger.apply(bid, NOW);

        assertThat(bid.getStatus()).isEqualTo(BidStatus.ACTIVE);
        assertThat(ledger.confirmations()).hasSize(1);
        assertThat(ledger.canceledBids()).isEmpty();
    }

    @Test
    @DisplayName("묶음 시작 전 ACTIVE가 있으면 새 최고가 입찰이 그것을 OUTBID로 만든다")
    void apply_existingActiveBid_isOutbid() {
        Auction auction = auctionClosingAt(NOW.plusDays(1));
        Bid existing = Bid.place(auction, UUID.randomUUID(), BigDecimal.valueOf(55_000));
        auction.updateHighestPrice(existing.getBidPrice());
        BidConfirmationLedger ledger = BidConfirmationLedger.open(auction, existing);
        Bid higher = pendingBid(auction, 56_000);

        ledger.apply(higher, NOW);

        assertThat(existing.getStatus()).isEqualTo(BidStatus.OUTBID);
        assertThat(ledger.outbidBids()).containsExactly(existing);
    }

    @Test
    @DisplayName("종료 30초 이내면 ACTIVE가 될 때마다 종료 시각을 5초씩 늘리고, 방송용으로 그 시점의 종료 시각을 남긴다")
    void apply_nearEnd_extendsOncePerConfirmation() {
        Auction auction = auctionClosingAt(NOW.plusSeconds(20));
        BidConfirmationLedger ledger = BidConfirmationLedger.open(auction, null);

        ledger.apply(pendingBid(auction, 50_000), NOW);
        ledger.apply(pendingBid(auction, 51_000), NOW);

        assertThat(auction.getEndedAt()).isEqualTo(NOW.plusSeconds(30));
        assertThat(ledger.confirmations()).extracting(BidConfirmationLedger.Confirmation::endedAt)
                .containsExactly(NOW.plusSeconds(25), NOW.plusSeconds(30));
    }
}
