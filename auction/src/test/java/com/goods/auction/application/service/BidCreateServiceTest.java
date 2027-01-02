package com.goods.auction.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import com.goods.auction.application.port.AuctionEventPort;
import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.entity.Bid;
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
class BidCreateServiceTest {

    @Mock
    AuctionRepository auctionRepository;
    @Mock
    BidRepository bidRepository;
    @Mock
    AuctionEventPort auctionEventPort;

    @InjectMocks
    BidCreateService bidCreateService;

    private Auction auction;
    private UUID auctionId;
    private UUID bidderId;

    @BeforeEach
    void setUp() {
        LocalDateTime now = LocalDateTime.now();
        auction = Auction.create(UUID.randomUUID(),
                                 "테스트 상품",
                                 "test/thumbnail.jpg",
                                 UUID.randomUUID(),
                                 new BigDecimal("10000"),
                                 new BigDecimal("1000"),
                                 now,
                                 now.plusHours(1));

        auction.start();
        auctionId = auction.getAuctionId();
        bidderId = UUID.randomUUID();
    }

    @Test
    void 첫_입찰은_PENDING으로_저장되고_입찰가의_10퍼센트를_보증금으로_요청한다() {
        given(auctionRepository.findByIdWithLock(auctionId)).willReturn(auction);
        given(bidRepository.findActiveByAuctionId(auctionId)).willReturn(Optional.empty());
        given(bidRepository.save(any())).willAnswer(inv -> inv.getArgument(0));

        Bid bid = bidCreateService.place(auctionId, bidderId, new BigDecimal("11000"));

        assertThat(bid.getStatus()).isEqualTo(BidStatus.PENDING);
        then(auctionEventPort).should()
                .requestBidFeeCharge(bid.getBidId(), auctionId, bidderId, new BigDecimal("1100"));
    }

    @Test
    void 다른_입찰자가_최고가일_때_더_높게_입찰하면_보증금_처리를_요청한다() {
        Bid previousBid = Bid.place(auction, UUID.randomUUID(), new BigDecimal("11000"));
        given(auctionRepository.findByIdWithLock(auctionId)).willReturn(auction);
        given(bidRepository.findActiveByAuctionId(auctionId)).willReturn(Optional.of(previousBid));
        given(bidRepository.save(any())).willAnswer(inv -> inv.getArgument(0));

        Bid bid = bidCreateService.place(auctionId, bidderId, new BigDecimal("12000"));

        assertThat(bid.getStatus()).isEqualTo(BidStatus.PENDING);
        then(auctionEventPort).should()
                .requestBidFeeCharge(bid.getBidId(), auctionId, bidderId, new BigDecimal("1200"));
    }
}
