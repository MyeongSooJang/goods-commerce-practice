package com.goods.auction.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import com.goods.auction.domain.entity.Auction;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ProductAuctionsTest {

    private static final LocalDateTime STARTED_AT = LocalDateTime.of(2027, 1, 1, 12, 0);
    private static final UUID SELLER_ID = UUID.randomUUID();

    @Test
    void 경매가_없는_상품은_수정할_수_있지만_일반_상품으로_바꿀_수_없다() {
        ProductAuctions auctions = new ProductAuctions(List.of());

        assertThat(auctions.isProductEditableAt(STARTED_AT)).isTrue();
        assertThat(auctions.isProductConvertible()).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"2027-01-01T10:59:59, true", "2027-01-01T11:00:00, false"})
    void 경매_시작_1시간_전부터_수정할_수_없다(LocalDateTime now, boolean editable) {
        ProductAuctions auctions = new ProductAuctions(List.of(waitingAuction()));

        assertThat(auctions.isProductEditableAt(now)).isEqualTo(editable);
        assertThat(auctions.isProductConvertible()).isFalse();
    }

    @Test
    void 진행_중이거나_결제_대기_중이거나_판매된_상품은_수정도_전환도_할_수_없다() {
        ProductAuctions ongoing = new ProductAuctions(List.of(ongoingAuction()));
        ProductAuctions pendingPayment = new ProductAuctions(List.of(pendingPaymentAuction()));
        ProductAuctions completed = new ProductAuctions(List.of(completedAuction()));

        assertThat(List.of(ongoing, pendingPayment, completed))
                .noneMatch(auctions -> auctions.isProductEditableAt(STARTED_AT.plusDays(30)))
                .noneMatch(ProductAuctions::isProductConvertible);
    }

    @Test
    void 시작까지_많이_남았어도_예약된_경매가_있으면_삭제할_수_없다() {
        ProductAuctions auctions = new ProductAuctions(List.of(waitingAuction()));

        assertThat(auctions.isProductEditableAt(STARTED_AT.minusDays(1))).isTrue();
        assertThat(auctions.isProductDeletable()).isFalse();
    }

    @Test
    void 경매가_없거나_유찰_또는_취소된_상품은_삭제할_수_있다() {
        assertThat(List.of(new ProductAuctions(List.of()),
                           new ProductAuctions(List.of(failedAuction())),
                           new ProductAuctions(List.of(canceledAuction()))))
                .allMatch(ProductAuctions::isProductDeletable);
    }

    @Test
    void 유찰된_상품은_수정과_전환을_할_수_있다() {
        ProductAuctions auctions = new ProductAuctions(List.of(failedAuction()));

        assertThat(auctions.isProductEditableAt(STARTED_AT)).isTrue();
        assertThat(auctions.isProductConvertible()).isTrue();
    }

    @Test
    void 취소만_된_상품은_일반_상품으로_바꿀_수_없다() {
        ProductAuctions auctions = new ProductAuctions(List.of(canceledAuction()));

        assertThat(auctions.isProductEditableAt(STARTED_AT)).isTrue();
        assertThat(auctions.isProductConvertible()).isFalse();
    }

    @Test
    void 유찰된_뒤_다시_연_경매가_있으면_전환할_수_없다() {
        ProductAuctions auctions = new ProductAuctions(List.of(failedAuction(), waitingAuction()));

        assertThat(auctions.isProductConvertible()).isFalse();
    }

    @Test
    void 유찰된_뒤_다시_연_경매를_취소하면_전환할_수_있다() {
        ProductAuctions auctions = new ProductAuctions(List.of(failedAuction(), canceledAuction()));

        assertThat(auctions.isProductConvertible()).isTrue();
    }

    private Auction waitingAuction() {
        return Auction.create(UUID.randomUUID(),
                              "경매 상품",
                              "test/thumbnail.jpg",
                              SELLER_ID,
                              new BigDecimal("10000"),
                              new BigDecimal("1000"),
                              STARTED_AT,
                              STARTED_AT.plusHours(1));
    }

    private Auction ongoingAuction() {
        Auction auction = waitingAuction();
        auction.start();
        return auction;
    }

    private Auction pendingPaymentAuction() {
        Auction auction = ongoingAuction();
        auction.changeToPendingPayment(STARTED_AT.plusHours(1));
        return auction;
    }

    private Auction completedAuction() {
        Auction auction = pendingPaymentAuction();
        auction.complete();
        return auction;
    }

    private Auction failedAuction() {
        Auction auction = ongoingAuction();
        auction.changeToFailed();
        return auction;
    }

    private Auction canceledAuction() {
        Auction auction = waitingAuction();
        auction.cancel(SELLER_ID, STARTED_AT.minusDays(1));
        return auction;
    }
}
