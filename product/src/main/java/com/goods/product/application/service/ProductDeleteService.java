package com.goods.product.application.service;

import com.goods.product.application.usecase.ProductDeleteUseCase;
import com.goods.product.common.exception.ProductNotFoundException;
import com.goods.product.domain.entity.Product;
import com.goods.product.domain.repository.ProductRepository;
import com.goods.product.infrastructure.messaging.kafka.ProductOutboxEventService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class ProductDeleteService implements ProductDeleteUseCase {

    private final ProductRepository productRepository;
    private final ProductOutboxEventService productOutboxEventService;

    @Override
    public void deleteProduct(String sellerId, String productId) {
        Product product = productRepository.findById(UUID.fromString(productId))
                .orElseThrow(ProductNotFoundException::new);

        product.validateSeller(UUID.fromString(sellerId));

        product.delete();

        productOutboxEventService.saveDeletedEvent(product);
    }
}
