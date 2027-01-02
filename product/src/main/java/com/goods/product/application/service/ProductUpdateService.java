package com.goods.product.application.service;

import com.goods.product.application.dto.ProductAvailabilityResult;
import com.goods.product.application.dto.ProductCheckCommand;
import com.goods.product.application.dto.ProductResult;
import com.goods.product.application.dto.ProductUpdateCommand;
import com.goods.product.application.port.ProductEventPort;
import com.goods.product.common.exception.ProductNotFoundException;
import com.goods.product.domain.entity.Category;
import com.goods.product.domain.entity.Product;
import com.goods.product.domain.entity.ProductImage;
import com.goods.product.domain.enumtype.ProductOrderStatus;
import com.goods.product.domain.enumtype.ProductStatus;
import com.goods.product.domain.model.Money;
import com.goods.product.domain.repository.CategoryRepository;
import com.goods.product.domain.repository.ProductRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class ProductUpdateService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final ProductEventPort productEventPort;
    private final ProductEditGuard productEditGuard;

    public ProductResult updateProduct(String sellerId, String productId, ProductUpdateCommand command) {
        Product product = findProduct(productId);
        validateSellerAuthorization(product, sellerId);

        productEditGuard.validateEditable(product);

        Category category = categoryRepository.findById(command.categoryId());

        product.updateProductInfo(command.title(), command.description(), new Money(command.price()));
        product.updateCategory(category);
        product.reviseStock(command.stockQuantity());

        Product saved = saveProduct(product);
        productEventPort.announceProductUpdated(saved);
        return ProductResult.from(saved);
    }

    public ProductResult increaseStock(String sellerId, String productId, Integer quantity) {
        Product product = findProductWithLock(productId);
        validateSellerAuthorization(product, sellerId);
        product.validateStockEditable();
        product.increaseStock(quantity);
        Product saved = saveProduct(product);
        return ProductResult.from(saved);
    }

    public ProductResult decreaseStock(String sellerId, String productId, Integer quantity) {
        Product product = findProductWithLock(productId);
        validateSellerAuthorization(product, sellerId);
        product.validateStockEditable();
        product.decreaseStock(quantity);
        Product saved = saveProduct(product);
        return ProductResult.from(saved);
    }

    public ProductResult updateStatus(String sellerId, String productId, ProductStatus status) {
        Product product = findProduct(productId);
        validateSellerAuthorization(product, sellerId);
        productEditGuard.validateEditable(product);
        product.updateStatus(status);
        Product saved = saveProduct(product);
        productEventPort.announceProductUpdated(saved);
        return ProductResult.from(saved);
    }

    public ProductResult restoreProduct(String sellerId, String productId) {
        Product product = findProduct(productId);
        validateSellerAuthorization(product, sellerId);
        product.restore();
        Product saved = saveProduct(product);
        productEventPort.announceProductUpdated(saved);
        return ProductResult.from(saved);
    }

    public List<ProductAvailabilityResult> deductStock(List<ProductCheckCommand> commands) {
        return commands.stream()
                .map(this::validateAndDeductStock)
                .toList();
    }

    private ProductAvailabilityResult validateAndDeductStock(ProductCheckCommand command) {
        Product product = productRepository.findByIdWithLock(command.productId())
                .orElse(null);

        if (product == null) {
            return ProductAvailabilityResult.notForSale(command.productId());
        }

        String thumbnail = productRepository.findThumbnailImageByProductId(command.productId())
                .map(ProductImage::getS3Key).orElse(null);

        ProductAvailabilityResult availability = ProductAvailabilityResult.of(product, command.quantity(), thumbnail);

        if (availability.getProductOrderStatus() == ProductOrderStatus.ORDERABLE) {
            product.decreaseStock(command.quantity());
            productRepository.save(product);
        }

        return availability;
    }

    private Product findProduct(String productId) {
        return productRepository.findById(UUID.fromString(productId))
                .orElseThrow(ProductNotFoundException::new);
    }

    private Product findProductWithLock(String productId) {
        return productRepository.findByIdWithLock(UUID.fromString(productId))
                .orElseThrow(ProductNotFoundException::new);
    }

    private void validateSellerAuthorization(Product product, String sellerId) {
        product.validateSeller(UUID.fromString(sellerId));
    }

    private Product saveProduct(Product product) {
        return productRepository.save(product);
    }
}
