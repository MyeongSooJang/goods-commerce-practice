package com.goods.product.application.service;

import com.goods.product.application.dto.ProductImageResult;
import com.goods.product.application.dto.ProductResult;
import com.goods.product.common.exception.ProductNotFoundException;
import com.goods.product.domain.entity.Product;
import com.goods.product.domain.entity.ProductImage;
import com.goods.product.domain.enumtype.ProductType;
import com.goods.product.domain.repository.CategoryRepository;
import com.goods.product.domain.repository.FileStorageRepository;
import com.goods.product.domain.repository.ProductImageRepository;
import com.goods.product.domain.repository.ProductRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProductSearchService {

    private final ProductRepository productRepository;
    private final ProductImageRepository productImageRepository;
    private final FileStorageRepository fileStorageRepository;
    private final CategoryRepository categoryRepository;

    public Page<ProductResult> findDisplayProducts(
            String categoryId,
            String keyword,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            ProductType type,
            Pageable pageable
    ) {
        List<UUID> categoryIds = collectCategoryIds(categoryId);

        return productRepository.findDisplayProductsWithFilters(
                        categoryIds, keyword, minPrice, maxPrice, type, withDefaultSort(pageable))
                .map(this::toListResult);
    }

    /**
     * 목록 응답: 썸네일 한 장만 포함한다.
     */
    private ProductResult toListResult(Product product) {
        List<ProductImageResult> images = productImageRepository.findThumbnailByProductId(product.getProductId())
                .map(ProductImage::getS3Key)
                .map(s3Key -> ProductImageResult.ofThumbnail(s3Key, fileStorageRepository.generatePresignedUrl(s3Key)))
                .map(List::of)
                .orElseGet(List::of);
        return new ProductResult(
                product.getProductId(),
                product.getSellerId(),
                product.getTitle(),
                product.getDescription(),
                product.getPrice(),
                product.getStockQuantity(),
                product.getStatus(),
                product.getType(),
                product.getCategory().getCategoryId(),
                product.getCategory().getName(),
                product.getCreatedAt(),
                images
        );
    }

    private Pageable withDefaultSort(Pageable pageable) {
        if (pageable.getSort().isSorted()) {
            return pageable;
        }
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "createdAt"));
    }

    /**
     * 선택한 카테고리와 그 하위 카테고리 ID를 모두 반환한다.
     */
    private List<UUID> collectCategoryIds(String categoryId) {
        if (categoryId == null || categoryId.isBlank()) {
            return null;
        }
        UUID id = UUID.fromString(categoryId);
        List<UUID> categoryIds = new ArrayList<>();
        categoryIds.add(id);
        categoryIds.addAll(categoryRepository.findAllDescendantIds(id));
        return categoryIds;
    }

    public Page<ProductResult> findPopularProducts(ProductType type, Pageable pageable) {
        Page<Product> products = productRepository.findPopularProducts(type, pageable);
        return products.map(product -> {
            List<ProductImage> images = productImageRepository.findByProductId(product.getProductId());
            return buildProductResult(product, images);
        });
    }

    public Page<ProductResult> getAllProducts(Pageable pageable) {
        Page<Product> products = productRepository.findAll(pageable);
        return products.map(product -> {
            List<ProductImage> images = productImageRepository.findByProductId(product.getProductId());
            return buildProductResult(product, images);
        });
    }

    public Page<ProductResult> findBySellerId(String sellerId, Pageable pageable) {
        Page<Product> products = productRepository.findBySellerId(UUID.fromString(sellerId), pageable);
        return products.map(product -> {
            List<ProductImage> images = productImageRepository.findByProductId(product.getProductId());
            return buildProductResult(product, images);
        });
    }

    public boolean hasActiveProductsBySellerId(String sellerId) {
        return productRepository.existsActiveBySellerId(UUID.fromString(sellerId));
    }

    @Transactional
    public ProductResult findById(String productId) {
        Product product = productRepository.findById(UUID.fromString(productId))
                .orElseThrow(ProductNotFoundException::new);
        product.increaseViewCount();
        productRepository.save(product);

        List<ProductImage> images = productImageRepository.findByProductId(UUID.fromString(productId));
        return buildProductResult(product, images);
    }

    public List<ProductResult> findByProductIds(List<UUID> productIds) {
        List<Product> products = productRepository.findAllByProductIdIn(productIds);
        return products.stream()
                .map(product -> {
                    List<ProductImage> images = productImageRepository.findByProductId(product.getProductId());
                    return buildProductResult(product, images);
                })
                .toList();
    }

    /**
     * ProductResult 생성 (Presigned URL 포함)
     */
    private ProductResult buildProductResult(Product product, List<ProductImage> images) {
        List<ProductImageResult> imageResults = images.stream()
                .map(image -> {
                    String presignedUrl = fileStorageRepository.generatePresignedUrl(image.getS3Key());
                    return ProductImageResult.from(image, presignedUrl);
                })
                .toList();

        return new ProductResult(
                product.getProductId(),
                product.getSellerId(),
                product.getTitle(),
                product.getDescription(),
                product.getPrice(),
                product.getStockQuantity(),
                product.getStatus(),
                product.getType(),
                product.getCategory().getCategoryId(),
                product.getCategory().getName(),
                product.getCreatedAt(),
                imageResults
        );
    }
}
