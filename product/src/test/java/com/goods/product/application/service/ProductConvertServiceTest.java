package com.goods.product.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;

import com.goods.product.application.port.AuctionPort;
import com.goods.product.application.port.ProductEventPort;
import com.goods.product.common.exception.NotAuctionProductException;
import com.goods.product.common.exception.ProductNotConvertibleException;
import com.goods.product.common.exception.SellerNotAuthorizedException;
import com.goods.product.domain.entity.Category;
import com.goods.product.domain.entity.Product;
import com.goods.product.domain.enumtype.ProductStatus;
import com.goods.product.domain.enumtype.ProductType;
import com.goods.product.domain.model.ProductAuctionStatus;
import com.goods.product.domain.repository.ProductRepository;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ProductConvertServiceTest {

    private static final UUID SELLER_ID = UUID.randomUUID();
    private static final BigDecimal NEW_PRICE = new BigDecimal("50000");

    @Mock private ProductRepository productRepository;
    @Mock private AuctionPort auctionPort;
    @Mock private ProductEventPort productEventPort;
    @InjectMocks private ProductConvertService productConvertService;

    @Test
    void 유찰된_경매_상품은_새_판매가와_재고_1개의_일반_상품이_된다() {
        Product product = savedProduct(ProductType.AUCTION);
        product.decreaseStock(1);
        given(auctionPort.findAuctionStatus(product.getProductId())).willReturn(new ProductAuctionStatus(true, true, true));

        productConvertService.convertToGeneral(SELLER_ID, product.getProductId(), NEW_PRICE);

        assertThat(product.getType()).isEqualTo(ProductType.GENERAL);
        assertThat(product.getPrice()).isEqualByComparingTo(NEW_PRICE);
        assertThat(product.getStockQuantity()).isEqualTo(1);
        assertThat(product.getStatus()).isEqualTo(ProductStatus.ACTIVE);
        assertThat(product.isDirectlyPurchasable()).isTrue();
    }

    @Test
    void 유찰되지_않은_경매_상품은_바꿀_수_없다() {
        Product product = savedProduct(ProductType.AUCTION);
        given(auctionPort.findAuctionStatus(product.getProductId())).willReturn(new ProductAuctionStatus(true, false, false));

        assertThatThrownBy(() -> productConvertService.convertToGeneral(SELLER_ID, product.getProductId(), NEW_PRICE))
                .isInstanceOf(ProductNotConvertibleException.class);
        assertThat(product.getType()).isEqualTo(ProductType.AUCTION);
    }

    @Test
    void 다른_판매자의_상품은_바꿀_수_없다() {
        Product product = savedProduct(ProductType.AUCTION);

        assertThatThrownBy(() -> productConvertService.convertToGeneral(UUID.randomUUID(), product.getProductId(), NEW_PRICE))
                .isInstanceOf(SellerNotAuthorizedException.class);
        verifyNoInteractions(auctionPort);
    }

    @Test
    void 이미_일반_상품이면_바꿀_수_없다() {
        Product product = savedProduct(ProductType.GENERAL);

        assertThatThrownBy(() -> productConvertService.convertToGeneral(SELLER_ID, product.getProductId(), NEW_PRICE))
                .isInstanceOf(NotAuctionProductException.class);
        verifyNoInteractions(auctionPort);
    }

    private Product savedProduct(ProductType type) {
        Product product = Product.create(SELLER_ID.toString(),
                                         "상품",
                                         "설명",
                                         new BigDecimal("1000"),
                                         1,
                                         Category.createRoot("잡화", "잡화", 1),
                                         type);
        given(productRepository.findByIdWithLock(product.getProductId())).willReturn(Optional.of(product));
        lenient().when(productRepository.save(product)).thenReturn(product);
        return product;
    }
}
