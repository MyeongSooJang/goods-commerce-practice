package com.goods.auction.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.auction.common.exception.CustomException;
import com.goods.auction.common.exception.domain.ProductAlreadyInAuctionException;
import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.model.Money;
import com.goods.auction.domain.repository.AuctionRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class AuctionCreateConcurrencyTest {

    private static final int REQUESTS = 10;

    @Autowired
    AuctionRepository auctionRepository;
    @Autowired
    JdbcTemplate jdbcTemplate;

    private final UUID productId = UUID.randomUUID();
    private final UUID sellerId = UUID.randomUUID();

    @AfterEach
    void tearDown() {
        jdbcTemplate.update("delete from auction.auction where product_id = ?", productId);
    }

    @Test
    void 같은_상품의_경매를_동시에_저장해도_하나만_남는다() {
        List<String> results = saveConcurrently();

        assertThat(results).filteredOn("SAVED"::equals).hasSize(1);
        assertThat(results).filteredOn("PRODUCT_ALREADY_IN_AUCTION"::equals).hasSize(REQUESTS - 1);
    }

    @Test
    void 취소된_경매의_상품은_다시_경매를_열_수_있다() {
        LocalDateTime now = LocalDateTime.now();
        Auction canceled = waitingAuction();
        canceled.cancel(sellerId, now);
        auctionRepository.save(canceled);

        assertThatCode(() -> auctionRepository.save(waitingAuction())).doesNotThrowAnyException();
        assertThatThrownBy(() -> auctionRepository.save(waitingAuction()))
                .isInstanceOf(ProductAlreadyInAuctionException.class);
    }

    private List<String> saveConcurrently() {
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newFixedThreadPool(REQUESTS)) {
            List<CompletableFuture<String>> futures = IntStream.range(0, REQUESTS)
                    .mapToObj(index -> CompletableFuture.supplyAsync(() -> saveAfter(start), executor))
                    .toList();
            start.countDown();
            return futures.stream().map(CompletableFuture::join).toList();
        }
    }

    private String saveAfter(CountDownLatch start) {
        try {
            start.await();
            auctionRepository.save(waitingAuction());
            return "SAVED";
        } catch (CustomException e) {
            return e.getErrorCode().name();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private Auction waitingAuction() {
        LocalDateTime startedAt = LocalDateTime.now().plusDays(1);
        return Auction.create(productId,
                              "동시 등록 테스트 상품",
                              "test/thumbnail.jpg",
                              sellerId,
                              new Money(10_000),
                              new Money(1_000),
                              startedAt,
                              startedAt.plusHours(1));
    }
}
