package com.goods.auction.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import com.goods.auction.application.port.AuctionEventPort;
import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.entity.Bid;
import com.goods.auction.domain.enumtype.BidStatus;
import com.goods.auction.domain.repository.AuctionRepository;
import com.goods.auction.domain.repository.BidRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.LongStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
class BidConfirmationConcurrencyTest {

    private static final int THREADS = 10;

    @MockitoBean
    AuctionEventPort auctionEventPort;

    @Autowired
    BidUpdateService bidUpdateService;
    @Autowired
    AuctionRepository auctionRepository;
    @Autowired
    BidRepository bidRepository;
    @Autowired
    JdbcTemplate jdbcTemplate;

    private Auction auction;
    private UUID auctionId;

    @BeforeEach
    void setUp() {
        LocalDateTime now = LocalDateTime.now();
        auction = Auction.create(UUID.randomUUID(),
                                 "동시 확정 테스트 상품",
                                 "test/thumbnail.jpg",
                                 UUID.randomUUID(),
                                 new BigDecimal("10000"),
                                 new BigDecimal("1000"),
                                 now,
                                 now.plusHours(1));
        auction.start();
        auction = auctionRepository.save(auction);
        auctionId = auction.getAuctionId();
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from auction.bid where auction_id = ?", auctionId);
        jdbcTemplate.update("delete from auction.auction where auction_id = ?", auctionId);
    }

    @Test
    void 같은_입찰의_결과가_동시에_여러_번_와도_확정은_취소되지_않는다() {
        UUID bidId = pendingBid(11_000);

        confirmConcurrently(Collections.nCopies(THREADS, bidId));

        assertThat(bidRepository.findById(bidId)).get().extracting(Bid::getStatus).isEqualTo(BidStatus.ACTIVE);
        then(auctionEventPort).should(never()).requestBidFeeRefund(any(), any(), any());
    }

    @Test
    void 여러_입찰이_동시에_확정돼도_가장_높은_입찰만_최고_입찰로_남는다() {
        List<UUID> bidIds = LongStream.rangeClosed(1, THREADS)
                .mapToObj(step -> pendingBid(10_000 + step * 1_000))
                .toList();

        confirmConcurrently(bidIds);

        assertThat(bidRepository.findActiveByAuctionId(auctionId)).get()
                .extracting(Bid::getBidId)
                .isEqualTo(bidIds.getLast());
        assertThat(auctionRepository.findById(auctionId).getCurrentHighestPrice()).isEqualByComparingTo("20000");
        assertThat(bidRepository.countByStatusForAuction(auctionId))
                .containsEntry(BidStatus.ACTIVE, 1L)
                .doesNotContainKey(BidStatus.PENDING);
    }

    private UUID pendingBid(long price) {
        return bidRepository.save(Bid.placePending(auction,
                                                   UUID.randomUUID(),
                                                   BigDecimal.valueOf(price),
                                                   LocalDateTime.now()))
                .getBidId();
    }

    private void confirmConcurrently(List<UUID> bidIds) {
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newFixedThreadPool(bidIds.size())) {
            List<CompletableFuture<Void>> futures = bidIds.stream()
                    .map(bidId -> CompletableFuture.runAsync(() -> activateAfter(start, bidId), executor))
                    .toList();
            start.countDown();
            futures.forEach(CompletableFuture::join);
        }
    }

    private void activateAfter(CountDownLatch start, UUID bidId) {
        try {
            start.await();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        bidUpdateService.activate(auctionId, bidId);
    }
}
