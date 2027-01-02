package com.goods.auction.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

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
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class AuctionPaymentConfirmServiceTest {

    private static final LocalDateTime WON_AT = LocalDateTime.of(2027, 1, 1, 12, 0);
    private static final LocalDateTime PAYMENT_DUE_AT = WON_AT.plusHours(24);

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
        service.confirm(auctionId, orderId, bid.getBidderId(), paidAt);
    }

    private void secondBidInherits() {
        firstBid.loseWin();
        secondBid.inherit();
        auction.passToRunnerUp(PAYMENT_DUE_AT.plusMinutes(1));
    }

    @Test
    void 기한_안에_결제하면_경매가_완료된다() {
        confirm(firstBid, PAYMENT_DUE_AT);

        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.COMPLETED);
        then(auctionEventPort).shouldHaveNoInteractions();
    }

    @Test
    void 기한을_넘긴_결제는_환불을_요청하고_낙찰로_인정하지_않는다() {
        confirm(firstBid, PAYMENT_DUE_AT.plusSeconds(1));

        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.PENDING_PAYMENT);
        then(auctionEventPort).should().requestLatePaymentRefund(auctionId, orderId, firstBid.getBidderId());
    }

    @Test
    void 승계_뒤에_도착한_1위의_늦은_결제는_2위의_결제로_처리하지_않고_환불한다() {
        secondBidInherits();

        confirm(firstBid, PAYMENT_DUE_AT.plusSeconds(30));

        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.PENDING_PAYMENT);
        then(auctionEventPort).should().requestLatePaymentRefund(auctionId, orderId, firstBid.getBidderId());
    }

    @Test
    void 제때_한_결제가_승계_뒤에_도착하면_관리자에게_경고만_한다(CapturedOutput output) {
        secondBidInherits();

        confirm(firstBid, PAYMENT_DUE_AT.minusSeconds(1));

        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.PENDING_PAYMENT);
        then(auctionEventPort).shouldHaveNoInteractions();
        assertThat(output).contains("[관리자 확인 필요]").contains(orderId.toString());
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
