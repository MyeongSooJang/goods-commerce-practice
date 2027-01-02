package com.goods.auction.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.times;

import com.goods.auction.application.port.AuctionEventPort;
import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.entity.Bid;
import com.goods.auction.domain.enumtype.AuctionStatus;
import com.goods.auction.domain.repository.AuctionRepository;
import com.goods.auction.domain.repository.BidRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AuctionPaymentConfirmServiceTest {

    private static final LocalDateTime WON_AT = LocalDateTime.of(2027, 1, 1, 12, 0);
    private static final LocalDateTime PAYMENT_DUE_AT = WON_AT.plusHours(24);
    private static final LocalDateTime RECEIVED_AT = PAYMENT_DUE_AT.plusMinutes(2);

    @Mock
    AuctionRepository auctionRepository;
    @Mock
    BidRepository bidRepository;
    @Mock
    AuctionEventPort auctionEventPort;

    @InjectMocks
    AuctionPaymentConfirmService service;

    private Auction auction;
    private UUID auctionId;
    private Bid firstBid;
    private Bid secondBid;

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
        auctionId = auction.getAuctionId();
        firstBid = Bid.place(auction, UUID.randomUUID(), new BigDecimal("100000"));
        secondBid = Bid.place(auction, UUID.randomUUID(), new BigDecimal("95000"));
        secondBid.outbid();
        given(auctionRepository.findByIdWithLock(auctionId)).willReturn(auction);
    }

    private final UUID orderId = UUID.randomUUID();

    private void confirm(Bid bid, LocalDateTime paidAt) {
        given(bidRepository.findWonBid(auctionId, bid.getBidderId())).willReturn(Optional.of(bid));
        service.confirm(auctionId, orderId, bid.getBidderId(), paidAt, RECEIVED_AT);
    }

    private void secondBidInherits() {
        firstBid.loseWin();
        secondBid.inherit();
        auction.passToSecond(PAYMENT_DUE_AT.plusMinutes(1));
    }

    @Test
    void 기한_안에_결제하면_경매가_완료된다() {
        confirm(firstBid, PAYMENT_DUE_AT);

        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.COMPLETED);
        then(auctionEventPort).shouldHaveNoInteractions();
    }

    @Test
    void 기한을_넘긴_결제는_주문_취소만_요청하고_낙찰로_인정하지_않는다() {
        confirm(firstBid, PAYMENT_DUE_AT.plusSeconds(1));

        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.PENDING_PAYMENT);
        then(auctionEventPort).should().requestPaidOrderCancel(auctionId, orderId, firstBid.getBidderId());
        then(auctionEventPort).shouldHaveNoMoreInteractions();
    }

    @Test
    void 승계_뒤에_도착한_1위의_늦은_결제는_주문만_취소하고_보증금은_돌려주지_않는다() {
        secondBidInherits();

        confirm(firstBid, PAYMENT_DUE_AT.plusSeconds(30));

        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.PENDING_PAYMENT);
        then(auctionEventPort).should().requestPaidOrderCancel(auctionId, orderId, firstBid.getBidderId());
        then(auctionEventPort).shouldHaveNoMoreInteractions();
    }

    @Test
    void 제때_한_결제가_승계_뒤에_두_번_도착해도_주문_취소와_보증금_반환을_요청하고_보증금은_한_번만_돌려준다() {
        secondBidInherits();

        confirm(firstBid, PAYMENT_DUE_AT);
        confirm(firstBid, PAYMENT_DUE_AT);

        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.PENDING_PAYMENT);
        then(auctionEventPort).should(times(2)).requestPaidOrderCancel(auctionId, orderId, firstBid.getBidderId());
        then(auctionEventPort).should(times(1)).requestForfeitedDepositReturn(firstBid);
    }

    @Test
    void 제때_한_2위의_결제가_유찰_뒤에_도착하면_주문_취소만_요청한다() {
        secondBidInherits();
        secondBid.loseWin();
        auction.changeToFailed();

        confirm(secondBid, PAYMENT_DUE_AT.plusHours(20));

        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.FAILED);
        then(auctionEventPort).should().requestPaidOrderCancel(auctionId, orderId, secondBid.getBidderId());
        then(auctionEventPort).shouldHaveNoMoreInteractions();
    }

    @Test
    void 취소된_주문의_결제가_환불됐다는_알림이_두_번_와도_보증금은_한_번만_돌려준다() {
        secondBidInherits();
        given(bidRepository.findWonBid(auctionId, firstBid.getBidderId())).willReturn(Optional.of(firstBid));

        service.returnLostWinDeposit(auctionId, firstBid.getBidderId(), PAYMENT_DUE_AT, RECEIVED_AT);
        service.returnLostWinDeposit(auctionId, firstBid.getBidderId(), PAYMENT_DUE_AT, RECEIVED_AT);

        then(auctionEventPort).should(times(1)).requestForfeitedDepositReturn(firstBid);
        then(auctionEventPort).shouldHaveNoMoreInteractions();
    }

    @Test
    void 승계한_2위가_기한_안에_결제하면_경매가_완료된다() {
        secondBidInherits();

        confirm(secondBid, PAYMENT_DUE_AT.plusHours(20));

        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.COMPLETED);
    }

    @Test
    void 같은_결제_완료가_다시_와도_완료_상태를_유지한다() {
        auction.complete();

        confirm(firstBid, PAYMENT_DUE_AT.minusHours(1));

        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.COMPLETED);
        then(auctionEventPort).shouldHaveNoInteractions();
    }
}
