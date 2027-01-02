package com.goods.product.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import com.goods.product.application.dto.ProductUpdateCommand;
import com.goods.product.application.port.AuctionPort;
import com.goods.product.application.port.ProductEventPort;
import com.goods.product.common.exception.AuctionLookupFailedException;
import com.goods.product.common.exception.ProductHasScheduledAuctionException;
import com.goods.product.common.exception.ProductLockedByAuctionException;
import com.goods.product.domain.entity.Category;
import com.goods.product.domain.entity.Product;
import com.goods.product.domain.enumtype.ProductStatus;
import com.goods.product.domain.enumtype.ProductType;
import com.goods.product.domain.model.ProductAuctionStatus;
import com.goods.product.domain.repository.CategoryRepository;
import com.goods.product.domain.repository.FileStorageRepository;
import com.goods.product.domain.repository.ProductImageRepository;
import com.goods.product.domain.repository.ProductRepository;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProductEditGuardTest {

    private static final UUID SELLER_ID = UUID.randomUUID();
    private static final ProductAuctionStatus LOCKED = new ProductAuctionStatus(false, false, false);

    @Mock private ProductRepository productRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private ProductImageRepository productImageRepository;
    @Mock private FileStorageRepository fileStorageRepository;
    @Mock private ProductEventPort productEventPort;
    @Mock private AuctionPort auctionPort;

    private ProductEditGuard guard;
    private Product auctionProduct;
    private UUID productId;

    @BeforeEach
    void setUp() {
        guard = new ProductEditGuard(auctionPort);
        auctionProduct = product(ProductType.AUCTION);
        productId = auctionProduct.getProductId();
        given(productRepository.findById(productId)).willReturn(Optional.of(auctionProduct));
        given(auctionPort.findAuctionStatus(productId)).willReturn(LOCKED);
    }

    @Test
    void 잠긴_경매_상품은_내용을_수정할_수_없다() {
        ProductUpdateCommand command = new ProductUpdateCommand("바꾼 제목", "설명", BigDecimal.TEN, 1, UUID.randomUUID());

        assertLocked(() -> updateService().updateProduct(SELLER_ID.toString(), productId.toString(), command));
        assertThat(auctionProduct.getTitle()).isEqualTo("상품");
    }

    @Test
    void 잠긴_경매_상품은_판매_상태를_바꿀_수_없다() {
        assertLocked(() -> updateService().updateStatus(SELLER_ID.toString(), productId.toString(), ProductStatus.INACTIVE));
        assertThat(auctionProduct.getStatus()).isEqualTo(ProductStatus.ACTIVE);
    }

    @Test
    void 잠긴_경매_상품은_삭제할_수_없다() {
        ProductDeleteService service = new ProductDeleteService(productRepository, productEventPort, guard);

        assertLocked(() -> service.deleteProduct(SELLER_ID.toString(), productId.toString()));
        assertThat(auctionProduct.isDeleted()).isFalse();
    }

    @Test
    void 예약된_경매가_있는_상품은_삭제할_수_없다() {
        given(auctionPort.findAuctionStatus(productId)).willReturn(new ProductAuctionStatus(true, false, false));
        ProductDeleteService service = new ProductDeleteService(productRepository, productEventPort, guard);

        assertThatThrownBy(() -> service.deleteProduct(SELLER_ID.toString(), productId.toString()))
                .isInstanceOf(ProductHasScheduledAuctionException.class);
        assertThat(auctionProduct.isDeleted()).isFalse();
    }

    @Test
    void 잠긴_경매_상품은_사진을_추가할_수_없다() {
        ProductImageUploadService service = new ProductImageUploadService(
                productRepository, productImageRepository, fileStorageRepository, productEventPort, guard);

        assertLocked(() -> service.uploadImage(SELLER_ID, productId, null, 0, true));
        verifyNoInteractions(fileStorageRepository, productImageRepository);
    }

    @Test
    void 잠긴_경매_상품은_대표_사진을_바꿀_수_없다() {
        ProductImageUpdateService service = new ProductImageUpdateService(
                productRepository, productImageRepository, productEventPort, guard);

        assertLocked(() -> service.changeThumbnail(SELLER_ID, productId, UUID.randomUUID()));
        verifyNoInteractions(productImageRepository);
    }

    @Test
    void 잠긴_경매_상품은_사진을_지울_수_없다() {
        ProductImageDeleteService service = new ProductImageDeleteService(
                productRepository, productImageRepository, fileStorageRepository, productEventPort, guard);

        assertLocked(() -> service.deleteImage(SELLER_ID, productId, UUID.randomUUID()));
        verifyNoInteractions(fileStorageRepository, productImageRepository);
    }

    @Test
    void 경매_상태를_확인하지_못하면_경매_상품의_수정을_거절한다() {
        given(auctionPort.findAuctionStatus(any())).willThrow(new AuctionLookupFailedException());

        assertThatThrownBy(() -> guard.validateEditable(auctionProduct)).isInstanceOf(AuctionLookupFailedException.class);
    }

    @Test
    void 일반_상품은_경매_상태를_묻지_않고_수정할_수_있다() {
        assertThatCode(() -> guard.validateEditable(product(ProductType.GENERAL))).doesNotThrowAnyException();
        verifyNoInteractions(auctionPort);
    }

    private ProductUpdateService updateService() {
        return new ProductUpdateService(productRepository, categoryRepository, productEventPort, guard);
    }

    private void assertLocked(ThrowingCallable callable) {
        assertThatThrownBy(callable).isInstanceOf(ProductLockedByAuctionException.class);
    }

    private Product product(ProductType type) {
        return Product.create(SELLER_ID.toString(),
                              "상품",
                              "설명",
                              new BigDecimal("1000"),
                              1,
                              Category.createRoot("잡화", "잡화", 1),
                              type);
    }
}
