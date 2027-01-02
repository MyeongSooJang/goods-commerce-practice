package com.goods.auction.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.auction.application.dto.AuctionCreateCommand;
import com.goods.auction.application.service.fake.InMemoryAuctionRepository;
import com.goods.auction.common.exception.domain.NotProductSellerException;
import com.goods.auction.common.exception.domain.ProductAlreadyInAuctionException;
import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.model.AuctionProduct;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuctionCreateServiceTest {

    private static final UUID SELLER_ID = UUID.randomUUID();
    private static final UUID PRODUCT_ID = UUID.randomUUID();

    private final InMemoryAuctionRepository auctionRepository = new InMemoryAuctionRepository();
    private final AuctionCreateService auctionCreateService = new AuctionCreateService(
            auctionRepository,
            productId -> new AuctionProduct(SELLER_ID, true, true, 1));

    @Test
    void 본인의_경매_상품이면_경매가_등록된다() {
        Auction auction = auctionCreateService.create(SELLER_ID, command());

        assertThat(auctionRepository.findById(auction.getAuctionId()).getProductId()).isEqualTo(PRODUCT_ID);
    }

    @Test
    void 다른_판매자의_상품이면_경매를_저장하지_않는다() {
        assertThatThrownBy(() -> auctionCreateService.create(UUID.randomUUID(), command()))
                .isInstanceOf(NotProductSellerException.class);
        assertThat(auctionRepository.existsInProgressByProductId(PRODUCT_ID)).isFalse();
    }

    @Test
    void 같은_상품으로_경매를_또_등록할_수_없다() {
        auctionCreateService.create(SELLER_ID, command());

        assertThatThrownBy(() -> auctionCreateService.create(SELLER_ID, command()))
                .isInstanceOf(ProductAlreadyInAuctionException.class);
    }

    private AuctionCreateCommand command() {
        return new AuctionCreateCommand(PRODUCT_ID,
                                        "경매 상품",
                                        "test/thumbnail.jpg",
                                        new BigDecimal("10000"),
                                        new BigDecimal("1000"),
                                        LocalDateTime.of(2027, 1, 1, 12, 0),
                                        60);
    }
}
