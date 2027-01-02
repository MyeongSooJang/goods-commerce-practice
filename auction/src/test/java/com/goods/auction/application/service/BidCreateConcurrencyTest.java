package com.goods.auction.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.goods.auction.application.port.AuctionEventPort;
import com.goods.auction.common.exception.CustomException;
import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.enumtype.BidStatus;
import com.goods.auction.domain.repository.AuctionRepository;
import com.goods.auction.domain.repository.BidRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
class BidCreateConcurrencyTest {

    private static final int REQUESTS = 10;

    @MockitoBean
    AuctionEventPort auctionEventPort;

    @Autowired
    BidCreateService bidCreateService;
    @Autowired
    AuctionRepository auctionRepository;
    @Autowired
    BidRepository bidRepository;
    @Autowired
    JdbcTemplate jdbcTemplate;

    private UUID auctionId;

    @BeforeEach
    void setUp() {
        LocalDateTime now = LocalDateTime.now();
        Auction auction = Auction.create(UUID.randomUUID(),
                                         "동시 입찰 테스트 상품",
                                         "test/thumbnail.jpg",
                                         UUID.randomUUID(),
                                         new BigDecimal("10000"),
                                         new BigDecimal("1000"),
                                         now,
                                         now.plusHours(1));
        auction.start();
        auctionId = auctionRepository.save(auction).getAuctionId();
    }

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from auction.bid where auction_id = ?", auctionId);
        jdbcTemplate.update("delete from auction.auction where auction_id = ?", auctionId);
    }

    @Test
    void 같은_입찰자가_동시에_여러_번_입찰해도_한_건만_접수된다() {
        UUID bidderId = UUID.randomUUID();

        List<String> results = placeConcurrently(IntStream.range(0, REQUESTS)
                                                         .mapToObj(index -> bidderId)
                                                         .toList());

        assertThat(results).filteredOn("ACCEPTED"::equals).hasSize(1);
        assertThat(results).filteredOn("PENDING_BID_EXISTS"::equals).hasSize(REQUESTS - 1);
        assertThat(bidRepository.countByStatusForAuction(auctionId)).containsEntry(BidStatus.PENDING, 1L);
    }

    @Test
    void 서로_다른_입찰자가_동시에_입찰하면_모두_접수된다() {
        List<String> results = placeConcurrently(IntStream.range(0, REQUESTS)
                                                         .mapToObj(index -> UUID.randomUUID())
                                                         .toList());

        assertThat(results).hasSize(REQUESTS).containsOnly("ACCEPTED");
    }

    private List<String> placeConcurrently(List<UUID> bidderIds) {
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newFixedThreadPool(bidderIds.size())) {
            List<CompletableFuture<String>> futures = bidderIds.stream()
                    .map(bidderId -> CompletableFuture.supplyAsync(() -> placeAfter(start, bidderId), executor))
                    .toList();
            start.countDown();
            return futures.stream().map(CompletableFuture::join).toList();
        }
    }

    private String placeAfter(CountDownLatch start, UUID bidderId) {
        try {
            start.await();
            bidCreateService.place(auctionId, bidderId, new BigDecimal("11000"));
            return "ACCEPTED";
        } catch (CustomException e) {
            return e.getErrorCode().name();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
