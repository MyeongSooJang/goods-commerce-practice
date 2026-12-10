package com.goods.product.application.dto;

import com.goods.product.domain.entity.Product;
import com.goods.product.domain.enumtype.ProductStatus;
import com.goods.product.domain.enumtype.ProductType;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * 상품과 이미지(presigned URL 포함)를 합친 조회 결과. Controller가 응답 본문으로 그대로 쓴다.
 */
public record ProductResult(
        UUID productId,
        UUID sellerId,
        String title,
        String description,
        BigDecimal price,
        Integer count,
        ProductStatus status,
        ProductType type,
        UUID categoryId,
        String categoryName,
        LocalDateTime createdAt,
        List<ProductImageResult> images
) {

    public static ProductResult from(Product product) {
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
                Collections.emptyList()
        );
    }
}
