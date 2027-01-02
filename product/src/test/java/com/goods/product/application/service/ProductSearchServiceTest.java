package com.goods.product.application.service;

import com.goods.product.application.dto.ProductResult;
import com.goods.product.common.exception.ProductNotFoundException;
import com.goods.product.domain.entity.Category;
import com.goods.product.domain.entity.Product;
import com.goods.product.domain.entity.ProductImage;
import com.goods.product.domain.enumtype.ProductType;
import com.goods.product.domain.repository.CategoryRepository;
import com.goods.product.domain.repository.FileStorageRepository;
import com.goods.product.domain.repository.ProductImageRepository;
import com.goods.product.domain.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;

/**
 * ProductSearchService 단위 테스트
 * - 상품 검색, 조회 관련 비즈니스 로직을 검증
 * - Repository를 Mocking하여 Service 계층만 독립적으로 테스트
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ProductSearchService 테스트")
class ProductSearchServiceTest {

    @Mock
    private ProductRepository productRepository;

    @Mock
    private ProductImageRepository productImageRepository;

    @Mock
    private FileStorageRepository fileStorageRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @InjectMocks
    private ProductSearchService productSearchService;

    private Category category;
    private Product product;
    private Pageable pageable;

    @BeforeEach
    void setUp() {
        category = createCategory("한식");
        product = createProduct("6ba7b810-9dad-11d1-80b4-00c04fd430c8", "김치찌개");
        pageable = PageRequest.of(0, 10);
    }

    @Nested
    @DisplayName("통합 필터 검색")
    class 통합_필터_검색 {

        // 정렬이 없으면 서비스가 createdAt 내림차순을 기본으로 붙인다
        private final Pageable defaultSorted = PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createdAt"));

        @Test
        void 필터가_없으면_썸네일_한_장을_담은_상품_목록을_반환한다() {
            // given
            given(productRepository.findDisplayProductsWithFilters(isNull(), isNull(), isNull(), isNull(), isNull(), eq(defaultSorted)))
                    .willReturn(new PageImpl<>(List.of(product)));
            givenThumbnail();

            // when
            Page<ProductResult> result = productSearchService.findDisplayProducts(
                    null, null, null, null, null, pageable
            );

            // then
            assertThat(result).hasSize(1);
            assertThat(result.getContent().get(0).title()).isEqualTo("김치찌개");
            assertThat(result.getContent().get(0).images()).hasSize(1);
        }

        @Test
        void 카테고리_ID로_검색하면_하위_카테고리까지_포함한다() {
            // given
            UUID parentId = category.getCategoryId();
            UUID childId = UUID.randomUUID();
            given(categoryRepository.findAllDescendantIds(parentId)).willReturn(List.of(childId));
            given(productRepository.findDisplayProductsWithFilters(eq(List.of(parentId, childId)), isNull(), isNull(), isNull(), isNull(), eq(defaultSorted)))
                    .willReturn(new PageImpl<>(List.of(product)));
            givenThumbnail();

            // when
            Page<ProductResult> result = productSearchService.findDisplayProducts(
                    parentId.toString(), null, null, null, null, pageable
            );

            // then
            assertThat(result).hasSize(1);
        }

        @Test
        void 키워드를_주면_키워드_조건으로_조회한_상품을_반환한다() {
            // given
            String keyword = "김치";
            given(productRepository.findDisplayProductsWithFilters(isNull(), eq(keyword), isNull(), isNull(), isNull(), eq(defaultSorted)))
                    .willReturn(new PageImpl<>(List.of(product)));
            givenThumbnail();

            // when
            Page<ProductResult> result = productSearchService.findDisplayProducts(
                    null, keyword, null, null, null, pageable
            );

            // then
            assertThat(result).hasSize(1);
        }

        @Test
        void 가격_범위를_주면_그_범위로_조회한_상품을_반환한다() {
            // given
            BigDecimal minPrice = new BigDecimal("5000");
            BigDecimal maxPrice = new BigDecimal("10000");
            given(productRepository.findDisplayProductsWithFilters(isNull(), isNull(), eq(minPrice), eq(maxPrice), isNull(), eq(defaultSorted)))
                    .willReturn(new PageImpl<>(List.of(product)));
            givenThumbnail();

            // when
            Page<ProductResult> result = productSearchService.findDisplayProducts(
                    null, null, minPrice, maxPrice, null, pageable
            );

            // then
            assertThat(result).hasSize(1);
        }

        @Test
        void 모든_필터를_주면_조건을_함께_적용해_조회한_상품을_반환한다() {
            // given
            UUID categoryId = category.getCategoryId();
            String keyword = "김치";
            BigDecimal minPrice = new BigDecimal("5000");
            BigDecimal maxPrice = new BigDecimal("10000");
            given(categoryRepository.findAllDescendantIds(categoryId)).willReturn(List.of());
            given(productRepository.findDisplayProductsWithFilters(eq(List.of(categoryId)), eq(keyword), eq(minPrice), eq(maxPrice), isNull(), eq(defaultSorted)))
                    .willReturn(new PageImpl<>(List.of(product)));
            givenThumbnail();

            // when
            Page<ProductResult> result = productSearchService.findDisplayProducts(
                    categoryId.toString(), keyword, minPrice, maxPrice, null, pageable
            );

            // then
            assertThat(result).hasSize(1);
        }

        @Test
        void 카테고리_ID가_빈_문자열이면_카테고리_조건_없이_조회한다() {
            // given
            given(productRepository.findDisplayProductsWithFilters(isNull(), isNull(), isNull(), isNull(), isNull(), eq(defaultSorted)))
                    .willReturn(new PageImpl<>(List.of(product)));
            givenThumbnail();

            // when
            Page<ProductResult> result = productSearchService.findDisplayProducts(
                    "", null, null, null, null, pageable
            );

            // then
            assertThat(result).hasSize(1);
            verify(categoryRepository, never()).findAllDescendantIds(any());
        }

        @Test
        void 요청에_정렬이_있으면_그_정렬을_그대로_사용한다() {
            // given
            Pageable priceAsc = PageRequest.of(0, 10, Sort.by(Sort.Direction.ASC, "price"));
            given(productRepository.findDisplayProductsWithFilters(isNull(), isNull(), isNull(), isNull(), isNull(), eq(priceAsc)))
                    .willReturn(new PageImpl<>(List.of(product)));
            givenThumbnail();

            // when
            Page<ProductResult> result = productSearchService.findDisplayProducts(
                    null, null, null, null, null, priceAsc
            );

            // then
            assertThat(result).hasSize(1);
        }

        @Test
        void 썸네일이_없으면_이미지_없이_반환한다() {
            // given
            given(productRepository.findDisplayProductsWithFilters(isNull(), isNull(), isNull(), isNull(), isNull(), eq(defaultSorted)))
                    .willReturn(new PageImpl<>(List.of(product)));
            given(productImageRepository.findThumbnailByProductId(any())).willReturn(Optional.empty());

            // when
            Page<ProductResult> result = productSearchService.findDisplayProducts(
                    null, null, null, null, null, pageable
            );

            // then
            assertThat(result.getContent().get(0).images()).isEmpty();
        }

        @Test
        void 검색_결과가_없으면_빈_페이지를_반환한다() {
            // given
            given(productRepository.findDisplayProductsWithFilters(isNull(), isNull(), isNull(), isNull(), isNull(), eq(defaultSorted)))
                    .willReturn(Page.empty());

            // when
            Page<ProductResult> result = productSearchService.findDisplayProducts(
                    null, null, null, null, null, pageable
            );

            // then
            assertThat(result).isEmpty();
        }

        private void givenThumbnail() {
            given(productImageRepository.findThumbnailByProductId(any()))
                    .willReturn(Optional.of(createProductImage(product.getProductId(), "thumbnail.jpg", true)));
            given(fileStorageRepository.generatePresignedUrl(anyString())).willReturn("http://presigned-url");
        }
    }

    @Nested
    @DisplayName("인기 상품 조회")
    class 인기_상품_조회 {

        @Test
        void 인기_상품이_있으면_그_상품을_담은_페이지를_반환한다() {
            // given
            Page<Product> productPage = new PageImpl<>(List.of(product));
            given(productRepository.findPopularProducts(isNull(), eq(pageable)))
                    .willReturn(productPage);

            // when
            Page<ProductResult> result = productSearchService.findPopularProducts(null, pageable);

            // then
            assertThat(result).hasSize(1);
            verify(productRepository, times(1)).findPopularProducts(isNull(), eq(pageable));
        }

        @Test
        void 인기_상품이_없으면_빈_페이지를_반환한다() {
            // given
            given(productRepository.findPopularProducts(isNull(), eq(pageable)))
                    .willReturn(Page.empty());

            // when
            Page<ProductResult> result = productSearchService.findPopularProducts(null, pageable);

            // then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("전체 상품 조회")
    class 전체_상품_조회 {

        @Test
        void 관리자_전체_조회는_저장된_상품을_페이지로_반환한다() {
            // given
            Page<Product> productPage = new PageImpl<>(List.of(product));
            given(productRepository.findAll(eq(pageable))).willReturn(productPage);

            // when
            Page<ProductResult> result = productSearchService.getAllProducts(pageable);

            // then
            assertThat(result).hasSize(1);
            verify(productRepository, times(1)).findAll(eq(pageable));
        }
    }

    @Nested
    @DisplayName("판매자별 상품 조회")
    class 판매자별_상품_조회 {

        @Test
        void 판매자의_상품이_있으면_그_상품을_담은_페이지를_반환한다() {
            // given
            String sellerId = "6ba7b810-9dad-11d1-80b4-00c04fd430c8";
            Page<Product> productPage = new PageImpl<>(List.of(product));
            given(productRepository.findBySellerId(any(UUID.class), eq(pageable)))
                    .willReturn(productPage);

            // when
            Page<ProductResult> result = productSearchService.findBySellerId(sellerId, pageable);

            // then
            assertThat(result).hasSize(1);
            verify(productRepository, times(1)).findBySellerId(any(UUID.class), eq(pageable));
        }

        @Test
        void 해당_판매자의_상품이_없으면_빈_페이지를_반환한다() {
            // given
            String sellerId = "6ba7b810-9dad-11d1-80b4-00c04fd430c8";
            given(productRepository.findBySellerId(any(UUID.class), eq(pageable)))
                    .willReturn(Page.empty());

            // when
            Page<ProductResult> result = productSearchService.findBySellerId(sellerId, pageable);

            // then
            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("상품 상세 조회")
    class 상품_상세_조회 {

        @Test
        void 상품_상세를_조회하면_조회수가_1_증가한다() {
            // given
            String productId = product.getProductId().toString();
            List<ProductImage> images = List.of(
                    createProductImage(product.getProductId(), "test.jpg", true)
            );
            int initialViewCount = product.getViewCount();

            given(productRepository.findById(any(UUID.class))).willReturn(Optional.of(product));
            given(productRepository.save(any(Product.class))).willReturn(product);
            given(productImageRepository.findByProductId(any(UUID.class))).willReturn(images);
            given(fileStorageRepository.generatePresignedUrl(anyString())).willReturn("http://presigned-url");

            // when
            ProductResult result = productSearchService.findById(productId);

            // then
            assertThat(result).isNotNull();
            assertThat(result.title()).isEqualTo("김치찌개");
            assertThat(product.getViewCount()).isEqualTo(initialViewCount + 1);
            verify(productRepository, times(1)).findById(any(UUID.class));
            verify(productRepository, times(1)).save(eq(product));
            verify(productImageRepository, times(1)).findByProductId(any(UUID.class));
        }

        @Test
        void 존재하지_않는_상품을_조회하면_예외가_발생한다() {
            // given
            String productId = UUID.randomUUID().toString();
            given(productRepository.findById(any(UUID.class))).willReturn(Optional.empty());

            // when & then
            assertThatThrownBy(() -> productSearchService.findById(productId))
                    .isInstanceOf(ProductNotFoundException.class);
            verify(productRepository, times(1)).findById(any(UUID.class));
            verify(productRepository, never()).save(any());
        }
    }

    // 테스트 헬퍼 메소드
    private Product createProduct(String sellerId, String title) {
        return Product.create(
                sellerId,
                title,
                "맛있는 " + title,
                new BigDecimal("8000"),
                50,
                category,
                ProductType.GENERAL
        );
    }

    private Category createCategory(String name) {
        return Category.createRoot(name, "테스트 카테고리", 1);
    }

    private ProductImage createProductImage(UUID productId, String s3Key, boolean isThumbnail) {
        return ProductImage.create(
                UUID.randomUUID(),
                productId,
                s3Key,
                1,
                isThumbnail,
                java.time.LocalDateTime.now()
        );
    }
}
