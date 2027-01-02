package com.goods.auction.infrastructure.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.goods.auction.common.exception.application.ProductLookupFailedException;
import com.goods.auction.common.exception.application.ProductNotFoundException;
import com.goods.auction.domain.model.AuctionProduct;
import feign.FeignException;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProductClientAdapterTest {

    private final UUID productId = UUID.randomUUID();
    private final UUID sellerId = UUID.randomUUID();
    private final ProductClient productClient = mock(ProductClient.class);
    private final ProductClientAdapter adapter = new ProductClientAdapter(productClient);

    @Test
    void 상품_응답을_경매_판단에_쓰는_상품으로_바꾼다() {
        given(productClient.findProductsByIds(List.of(productId)))
                .willReturn(List.of(new ProductResponse(productId, sellerId, "AUCTION", "SOLD_OUT", 0)));

        assertThat(adapter.findProduct(productId)).isEqualTo(new AuctionProduct(sellerId, true, false, 0));
    }

    @Test
    void 상품이_없으면_상품_없음으로_알린다() {
        given(productClient.findProductsByIds(List.of(productId))).willReturn(List.of());

        assertThatThrownBy(() -> adapter.findProduct(productId)).isInstanceOf(ProductNotFoundException.class);
    }

    @Test
    void 상품_서비스가_응답하지_않으면_조회_실패로_알린다() {
        given(productClient.findProductsByIds(List.of(productId))).willThrow(mock(FeignException.class));

        assertThatThrownBy(() -> adapter.findProduct(productId)).isInstanceOf(ProductLookupFailedException.class);
    }
}
