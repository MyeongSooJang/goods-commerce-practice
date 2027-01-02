package com.goods.product.application.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import com.goods.product.application.port.ProductEventPort;
import com.goods.product.common.exception.SellerNotAuthorizedException;
import com.goods.product.domain.entity.Category;
import com.goods.product.domain.entity.Product;
import com.goods.product.domain.enumtype.ProductType;
import com.goods.product.domain.model.Money;
import com.goods.product.domain.repository.FileStorageRepository;
import com.goods.product.domain.repository.ProductImageRepository;
import com.goods.product.domain.repository.ProductRepository;
import java.util.Optional;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ProductImageOwnerTest {

    private static final UUID OTHER_SELLER_ID = UUID.randomUUID();

    @Mock private ProductRepository productRepository;
    @Mock private ProductImageRepository productImageRepository;
    @Mock private FileStorageRepository fileStorageRepository;
    @Mock private ProductEventPort productEventPort;
    @Mock private ProductEditGuard productEditGuard;

    private UUID productId;

    @BeforeEach
    void setUp() {
        Product product = Product.create(UUID.randomUUID().toString(),
                                         "상품",
                                         "설명",
                                         new Money(1_000),
                                         1,
                                         Category.createRoot("잡화", "잡화", 1),
                                         ProductType.GENERAL);
        productId = product.getProductId();
        given(productRepository.findById(productId)).willReturn(Optional.of(product));
    }

    @Test
    void 다른_판매자의_상품에는_사진을_추가할_수_없다() {
        ProductImageUploadService service = new ProductImageUploadService(
                productRepository, productImageRepository, fileStorageRepository, productEventPort, productEditGuard);

        assertRejected(() -> service.uploadImage(OTHER_SELLER_ID, productId, null, 0, true));
    }

    @Test
    void 다른_판매자의_상품은_대표_사진을_바꿀_수_없다() {
        ProductImageUpdateService service = new ProductImageUpdateService(
                productRepository, productImageRepository, productEventPort, productEditGuard);

        assertRejected(() -> service.changeThumbnail(OTHER_SELLER_ID, productId, UUID.randomUUID()));
    }

    @Test
    void 다른_판매자의_상품_사진은_지울_수_없다() {
        ProductImageDeleteService service = new ProductImageDeleteService(
                productRepository, productImageRepository, fileStorageRepository, productEventPort, productEditGuard);

        assertRejected(() -> service.deleteImage(OTHER_SELLER_ID, productId, UUID.randomUUID()));
    }

    private void assertRejected(ThrowingCallable callable) {
        assertThatThrownBy(callable).isInstanceOf(SellerNotAuthorizedException.class);
        verifyNoInteractions(fileStorageRepository, productImageRepository);
    }
}
