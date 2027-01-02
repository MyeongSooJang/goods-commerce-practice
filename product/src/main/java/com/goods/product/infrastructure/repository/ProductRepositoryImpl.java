package com.goods.product.infrastructure.repository;

import com.goods.product.domain.entity.Product;
import com.goods.product.domain.entity.ProductImage;
import com.goods.product.domain.enumtype.ProductStatus;
import com.goods.product.domain.enumtype.ProductType;
import com.goods.product.domain.model.Money;
import com.goods.product.domain.repository.ProductRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ProductRepositoryImpl implements ProductRepository {

    private final ProductJpaRepository jpaRepository;
    private final ProductImageJpaRepository imageJpaRepository;

    @Override
    public Product save(Product product) {
        return jpaRepository.save(product);
    }

    @Override
    public Page<Product> findAll(Pageable pageable) {
        return jpaRepository.findAll(pageable);
    }

    @Override
    public Page<Product> findDisplayProductsWithFilters(
            List<UUID> categoryIds,
            String keyword,
            Long minPrice,
            Long maxPrice,
            ProductType type,
            Pageable pageable
    ) {
        return jpaRepository.findDisplayProductsWithFilters(categoryIds,
                                                            keyword,
                                                            toMoney(minPrice),
                                                            toMoney(maxPrice),
                                                            type,
                                                            ProductStatus.ACTIVE,
                                                            pageable);
    }

    private Money toMoney(Long amount) {
        return amount == null ? null : new Money(amount);
    }

    @Override
    public Page<Product> findPopularProducts(ProductType type, Pageable pageable) {
        return jpaRepository.findPopularProducts(type, pageable);
    }

    @Override
    public Page<Product> findBySellerId(UUID sellerId, Pageable pageable) {
        return jpaRepository.findBySellerId(sellerId, pageable);
    }

    @Override
    public boolean existsActiveBySellerId(UUID sellerId) {
        return jpaRepository.existsBySellerIdAndStatusAndDeletedAtIsNull(sellerId, ProductStatus.ACTIVE);
    }

    @Override
    public Optional<Product> findById(UUID productId) {
        return jpaRepository.findById(productId);
    }

    @Override
    public Optional<Product> findByIdWithLock(UUID productId) {
        return jpaRepository.findByIdWithLock(productId);
    }

    @Override
    public List<Product> findAllByProductIdIn(List<UUID> productIds) {
        return jpaRepository.findAllByProductIdIn(productIds);
    }

    @Override
    public Optional<ProductImage> findThumbnailImageByProductId(UUID productId) {
        return imageJpaRepository.findThumbnailByProductId(productId);
    }
}
