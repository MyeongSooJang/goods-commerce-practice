package com.goods.product.infrastructure.repository;

import com.goods.product.domain.entity.Product;
import com.goods.product.domain.enumtype.ProductStatus;
import com.goods.product.domain.enumtype.ProductType;
import com.goods.product.domain.model.Money;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductJpaRepository extends JpaRepository<Product, UUID> {

    @Query("""
        SELECT p
        FROM Product p
        WHERE p.status = :status
          AND p.deletedAt IS NULL
          AND (:categoryIds IS NULL OR p.category.categoryId IN :categoryIds)
          AND (COALESCE(:keyword, '') = ''
              OR p.title LIKE CONCAT('%', :keyword, '%')
              OR p.description LIKE CONCAT('%', :keyword, '%'))
          AND (:minPrice IS NULL OR p.price >= :minPrice)
          AND (:maxPrice IS NULL OR p.price <= :maxPrice)
          AND (:type IS NULL OR p.type = :type)
        """)
    Page<Product> findDisplayProductsWithFilters(
            @Param("categoryIds") List<UUID> categoryIds,
            @Param("keyword") String keyword,
            @Param("minPrice") Money minPrice,
            @Param("maxPrice") Money maxPrice,
            @Param("type") ProductType type,
            @Param("status") ProductStatus status,
            Pageable pageable
    );

    @Query("""
        SELECT p
        FROM Product p
        WHERE p.status = 'ACTIVE'
          AND p.deletedAt IS NULL
          AND (:type IS NULL OR p.type = :type)
        ORDER BY p.viewCount DESC, p.createdAt DESC
        """)
    Page<Product> findPopularProducts(@Param("type") ProductType type, Pageable pageable);

    Page<Product> findBySellerId(UUID sellerId, Pageable pageable);

    boolean existsBySellerIdAndStatusAndDeletedAtIsNull(UUID sellerId, ProductStatus status);

    Optional<Product> findById(UUID productId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Product p WHERE p.productId = :productId")
    Optional<Product> findByIdWithLock(@Param("productId") UUID productId);

    List<Product> findAllByProductIdIn(List<UUID> productIds);
}
