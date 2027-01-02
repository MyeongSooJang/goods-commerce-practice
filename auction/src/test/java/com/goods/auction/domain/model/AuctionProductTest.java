package com.goods.auction.domain.model;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.auction.common.exception.domain.NotAuctionProductException;
import com.goods.auction.common.exception.domain.NotProductSellerException;
import com.goods.auction.common.exception.domain.ProductAlreadyInAuctionException;
import com.goods.auction.common.exception.domain.ProductNotOnSaleException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class AuctionProductTest {

    private static final UUID SELLER_ID = UUID.randomUUID();

    @Test
    void 본인의_판매_중인_경매_상품은_경매에_올릴_수_있다() {
        AuctionProduct product = new AuctionProduct(SELLER_ID, true, true, 1);

        assertThatCode(() -> product.validateAuctionable(SELLER_ID, false)).doesNotThrowAnyException();
    }

    @Test
    void 다른_판매자의_상품은_경매에_올릴_수_없다() {
        AuctionProduct product = new AuctionProduct(SELLER_ID, true, true, 1);

        assertThatThrownBy(() -> product.validateAuctionable(UUID.randomUUID(), false))
                .isInstanceOf(NotProductSellerException.class);
    }

    @Test
    void 일반_상품은_경매에_올릴_수_없다() {
        AuctionProduct product = new AuctionProduct(SELLER_ID, false, true, 1);

        assertThatThrownBy(() -> product.validateAuctionable(SELLER_ID, false))
                .isInstanceOf(NotAuctionProductException.class);
    }

    @Test
    void 이미_경매가_진행_중인_상품은_다시_경매에_올릴_수_없다() {
        AuctionProduct product = new AuctionProduct(SELLER_ID, true, true, 1);

        assertThatThrownBy(() -> product.validateAuctionable(SELLER_ID, true))
                .isInstanceOf(ProductAlreadyInAuctionException.class);
    }

    @ParameterizedTest
    @CsvSource({"false, 1", "true, 0"})
    void 판매_중이_아니거나_재고가_없으면_경매에_올릴_수_없다(boolean active, int stockQuantity) {
        AuctionProduct product = new AuctionProduct(SELLER_ID, true, active, stockQuantity);

        assertThatThrownBy(() -> product.validateAuctionable(SELLER_ID, false))
                .isInstanceOf(ProductNotOnSaleException.class);
    }
}
