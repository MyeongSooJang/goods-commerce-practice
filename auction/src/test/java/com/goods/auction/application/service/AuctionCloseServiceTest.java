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
class AuctionCloseServiceTest {

    private static final LocalDateTime ENDED_AT = LocalDateTime.of(2027, 1, 1, 12, 0);
    private static final String DELAY_WARNING = "[관리자 확인 필요]";

    @Mock
    AuctionRepository auctionRepository;
    @Mock
    BidRepository bidRepository;
    @Mock
    AuctionEventPort auctionEventPort;

    @InjectMocks
    AuctionCloseService auctionCloseService;

    private Auction auction;
    private UUID auctionId;

    @BeforeEach
    void setUp() {
        auction = Auction.create(UUID.randomUUID(),
                                 "테스트 상품",
                                 "test/thumbnail.jpg",
                                 UUID.randomUUID(),
                                 new BigDecimal("10000"),
                                 new BigDecimal("1000"),
                                 ENDED_AT.minusHours(1),
                                 ENDED_AT);
        auction.start();
        auctionId = auction.getAuctionId();
        given(auctionRepository.findByIdWithLock(auctionId)).willReturn(auction);
    }

    @Test
    void 최고_입찰이_있으면_낙찰을_알리고_보증금을_뺀_금액을_청구한다() {
        Bid winningBid = Bid.place(auction, UUID.randomUUID(), new BigDecimal("11000"));
        given(bidRepository.findActiveByAuctionId(auctionId)).willReturn(Optional.of(winningBid));

        auctionCloseService.close(auctionId, ENDED_AT);

        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.PENDING_PAYMENT);
        then(auctionEventPort).should().announceAuctionWon(auction,
                                                           winningBid.getBidderId(),
                                                           new BigDecimal("11000"),
                                                           new BigDecimal("9900"));
        then(auctionEventPort).should().announceClosedSold(auction, new BigDecimal("11000"));
    }

    @Test
    void 마감이_늦게_처리되면_처리된_시각부터_결제_기한을_센다() {
        LocalDateTime closedAt = ENDED_AT.plusSeconds(40);
        Bid winningBid = Bid.place(auction, UUID.randomUUID(), new BigDecimal("11000"));
        given(bidRepository.findActiveByAuctionId(auctionId)).willReturn(Optional.of(winningBid));

        auctionCloseService.close(auctionId, closedAt);

        assertThat(auction.getPaymentDueAt()).isEqualTo(closedAt.plusHours(24));
    }

    @Test
    void 입찰이_없으면_유찰로_마감한다() {
        given(bidRepository.findActiveByAuctionId(auctionId)).willReturn(Optional.empty());

        auctionCloseService.close(auctionId, ENDED_AT);

        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.FAILED);
        then(auctionEventPort).should().announceClosedUnsold(auction);
    }

    @Test
    void 확인_중인_입찰이_있으면_마감을_미룬다(CapturedOutput output) {
        given(bidRepository.existsPendingBid(auctionId)).willReturn(true);

        auctionCloseService.close(auctionId, ENDED_AT.plusSeconds(60));

        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.ONGOING);
        then(auctionEventPort).shouldHaveNoInteractions();
        assertThat(output).doesNotContain(DELAY_WARNING);
    }

    @Test
    void 마감이_1분을_넘게_미뤄지면_취소하지_않고_관리자에게_경고한다(CapturedOutput output) {
        given(bidRepository.existsPendingBid(auctionId)).willReturn(true);

        auctionCloseService.close(auctionId, ENDED_AT.plusSeconds(61));

        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.ONGOING);
        assertThat(output).contains(DELAY_WARNING).contains(auctionId.toString());
    }

    @Test
    void 확정으로_마감이_연장됐으면_마감하지_않는다() {
        auction.extendForConfirmedBid(ENDED_AT.minusSeconds(1), ENDED_AT.plusSeconds(1));

        auctionCloseService.close(auctionId, ENDED_AT.plusSeconds(2));

        assertThat(auction.getStatus()).isEqualTo(AuctionStatus.ONGOING);
        then(auctionEventPort).shouldHaveNoInteractions();
    }
}
