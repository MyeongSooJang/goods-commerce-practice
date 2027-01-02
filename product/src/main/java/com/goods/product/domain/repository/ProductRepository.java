package com.goods.product.domain.repository;

import com.goods.product.domain.entity.Product;
import com.goods.product.domain.entity.ProductImage;
import com.goods.product.domain.enumtype.ProductType;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ProductRepository {

    Product save(Product product);

    Page<Product> findAll(Pageable pageable);

    Page<Product> findDisplayProductsWithFilters(
            List<UUID> categoryIds,
            String keyword,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            ProductType type,
            Pageable pageable
    );

    Page<Product> findPopularProducts(ProductType type, Pageable pageable);

    Page<Product> findBySellerId(UUID sellerId, Pageable pageable);

    boolean existsActiveBySellerId(UUID sellerId);

    Optional<Product> findById(UUID productId);

    Optional<Product> findByIdWithLock(UUID productId);

    List<Product> findAllByProductIdIn(List<UUID> productIds);

    Optional<ProductImage> findThumbnailImageByProductId(UUID productId);
}
