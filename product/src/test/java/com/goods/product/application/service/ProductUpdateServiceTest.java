package com.goods.product.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import com.goods.product.application.dto.ProductAvailabilityResult;
import com.goods.product.application.dto.ProductCheckCommand;
import com.goods.product.application.port.ProductEventPort;
import com.goods.product.common.exception.AuctionStockFixedException;
import com.goods.product.domain.entity.Category;
import com.goods.product.domain.entity.Product;
import com.goods.product.domain.enumtype.ProductOrderStatus;
import com.goods.product.domain.enumtype.ProductType;
import com.goods.product.domain.model.Money;
import com.goods.product.domain.repository.CategoryRepository;
import com.goods.product.domain.repository.ProductRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ProductUpdateServiceTest {

    private static final String SELLER_ID = UUID.randomUUID().toString();

    @Mock private ProductRepository productRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private ProductEventPort productEventPort;
    @Mock private ProductEditGuard productEditGuard;
    @InjectMocks private ProductUpdateService productUpdateService;

    private Product auctionProduct;

    @BeforeEach
    void setUp() {
        auctionProduct = Product.create(SELLER_ID,
                                        "경매 상품",
                                        "설명",
                                        new Money(1_000),
                                        1,
                                        Category.createRoot("잡화", "잡화", 1),
                                        ProductType.AUCTION);
        given(productRepository.findByIdWithLock(auctionProduct.getProductId())).willReturn(Optional.of(auctionProduct));
    }

    @Test
    void 경매_상품을_일반_주문하면_판매_불가로_답하고_재고를_줄이지_않는다() {
        // when
        List<ProductAvailabilityResult> results = productUpdateService.deductStock(
                List.of(new ProductCheckCommand(auctionProduct.getProductId(), 1)));

        // then
        assertThat(results).extracting(ProductAvailabilityResult::getProductOrderStatus)
                .containsExactly(ProductOrderStatus.NOT_FOR_SALE);
        assertThat(auctionProduct.getStockQuantity()).isEqualTo(1);
    }

    @Test
    void 판매자는_경매_상품의_재고를_줄일_수_없다() {
        // given
        String productId = auctionProduct.getProductId().toString();

        // when & then
        assertThatThrownBy(() -> productUpdateService.decreaseStock(SELLER_ID, productId, 1))
                .isInstanceOf(AuctionStockFixedException.class);
        assertThat(auctionProduct.getStockQuantity()).isEqualTo(1);
    }

    @Test
    void 판매자는_경매_상품의_재고를_늘릴_수_없다() {
        // given
        String productId = auctionProduct.getProductId().toString();

        // when & then
        assertThatThrownBy(() -> productUpdateService.increaseStock(SELLER_ID, productId, 1))
                .isInstanceOf(AuctionStockFixedException.class);
        assertThat(auctionProduct.getStockQuantity()).isEqualTo(1);
    }
}
