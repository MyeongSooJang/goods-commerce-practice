package com.goods.auction.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.goods.auction.application.port.AuctionEventPort;
import com.goods.auction.common.exception.CustomException;
import com.goods.auction.common.exception.ErrorCode;
import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.entity.Bid;
import com.goods.auction.domain.enumtype.AuctionStatus;
import com.goods.auction.domain.enumtype.BidStatus;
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
class AuctionWinnerChangeServiceTest {

    private static final LocalDateTime WON_AT = LocalDateTime.of(2027, 1, 1, 12, 0);
    private static final LocalDateTime PAYMENT_DUE_AT = WON_AT.plusHours(24);
    private static final LocalDateTime EXPIRED_AT = PAYMENT_DUE_AT.plusMinutes(1);

    @Mock
    AuctionRepository auctionRepository;
    @Mock
    BidRepository bidRepository;
    @Mock
    AuctionEventPort auctionEventPort;

    @InjectMocks
    AuctionWinnerChangeService service;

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

    private void secondBidInherits() {
        firstBid.loseWin();
        secondBid.inherit();
        auction.passToRunnerUp(EXPIRED_AT);
    }

    @Test
    void 낙찰자가_결제하지_않으면_보증금을_몰수하고_2위에게_넘긴다() {
        given(bidRepository.findWinner(auctionId)).willReturn(Optional.of(firstBid));
        given(bidRepository.findRunnerUp(auctionId, firstBid.getBidderId())).willReturn(Optional.of(secondBid));

        service.expire(auctionId, EXPIRED_AT);

        assertThat(firstBid.getStatus()).isEqualTo(BidStatus.FORFEITED);
        assertThat(secondBid.getStatus()).isEqualTo(BidStatus.INHERITED);
        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.PENDING_PAYMENT);
        assertThat(auction.getPaymentDueAt()).isEqualTo(EXPIRED_AT.plusHours(24));
        then(auctionEventPort).should().requestBidFeeForfeit(firstBid);
        then(auctionEventPort).should().announceRunnerUpWon(auction, secondBid);
        then(auctionEventPort).shouldHaveNoMoreInteractions();
    }

    @Test
    void 입찰자가_한_명뿐이면_보증금을_몰수하고_유찰한다() {
        given(bidRepository.findWinner(auctionId)).willReturn(Optional.of(firstBid));
        given(bidRepository.findRunnerUp(auctionId, firstBid.getBidderId())).willReturn(Optional.empty());

        service.expire(auctionId, EXPIRED_AT);

        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.FAILED);
        then(auctionEventPort).should().requestBidFeeForfeit(firstBid);
        then(auctionEventPort).should().announceClosedUnsold(auction);
    }

    @Test
    void 승계한_2위도_결제하지_않으면_몰수_없이_유찰한다() {
        secondBidInherits();
        given(bidRepository.findWinner(auctionId)).willReturn(Optional.of(secondBid));

        service.expire(auctionId, EXPIRED_AT.plusHours(24).plusMinutes(1));

        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.FAILED);
        assertThat(secondBid.getStatus()).isEqualTo(BidStatus.LAPSED);
        then(auctionEventPort).should().announceClosedUnsold(auction);
        then(auctionEventPort).shouldHaveNoMoreInteractions();
    }

    @Test
    void 기한에서_1분이_지나기_전에는_낙찰을_유지한다() {
        service.expire(auctionId, EXPIRED_AT.minusSeconds(1));

        assertThat(firstBid.isWinner()).isTrue();
        then(auctionEventPort).shouldHaveNoInteractions();
    }

    @Test
    void 낙찰자가_포기하면_기한_전이라도_바로_몰수하고_2위에게_넘긴다() {
        LocalDateTime gaveUpAt = WON_AT.plusHours(2);
        given(bidRepository.findWinner(auctionId)).willReturn(Optional.of(firstBid));
        given(bidRepository.findRunnerUp(auctionId, firstBid.getBidderId())).willReturn(Optional.of(secondBid));

        service.giveUp(auctionId, firstBid.getBidderId(), gaveUpAt);

        assertThat(firstBid.isForfeited()).isTrue();
        assertThat(auction.getPaymentDueAt()).isEqualTo(gaveUpAt.plusHours(24));
        then(auctionEventPort).should().requestBidFeeForfeit(firstBid);
        then(auctionEventPort).should().announceRunnerUpWon(auction, secondBid);
    }

    @Test
    void 승계한_2위가_거절하면_바로_유찰한다() {
        secondBidInherits();
        given(bidRepository.findWinner(auctionId)).willReturn(Optional.of(secondBid));

        service.giveUp(auctionId, secondBid.getBidderId(), EXPIRED_AT.plusHours(1));

        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.FAILED);
        then(auctionEventPort).should().announceClosedUnsold(auction);
        then(auctionEventPort).shouldHaveNoMoreInteractions();
    }

    @Test
    void 낙찰자가_아니면_포기할_수_없다() {
        given(bidRepository.findWinner(auctionId)).willReturn(Optional.of(firstBid));

        assertThatThrownBy(() -> service.giveUp(auctionId, secondBid.getBidderId(), WON_AT))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.NOT_AUCTION_WINNER);
        then(auctionEventPort).shouldHaveNoInteractions();
    }

    @Test
    void 결제가_끝난_낙찰은_포기할_수_없다() {
        auction.complete();

        assertThatThrownBy(() -> service.giveUp(auctionId, firstBid.getBidderId(), WON_AT))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.AUCTION_NOT_PENDING_PAYMENT);
    }
}
