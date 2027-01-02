package com.goods.product.application.service;

import com.goods.product.application.port.ProductEventPort;
import com.goods.product.common.exception.ProductNotFoundException;
import com.goods.product.domain.entity.Product;
import com.goods.product.domain.repository.ProductRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class ProductDeleteService {

    private final ProductRepository productRepository;
    private final ProductEventPort productEventPort;
    private final ProductEditGuard productEditGuard;

    public void deleteProduct(String sellerId, String productId) {
        Product product = productRepository.findById(UUID.fromString(productId))
                .orElseThrow(ProductNotFoundException::new);

        product.validateSeller(UUID.fromString(sellerId));
        productEditGuard.validateDeletable(product);

        product.delete();

        productEventPort.announceProductDeleted(product);
    }
}
