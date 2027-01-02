package com.goods.product.application.service;

import com.goods.product.common.exception.ProductNotFoundException;
import com.goods.product.domain.entity.Product;
import com.goods.product.domain.repository.ProductRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuctionStockRestoreService {

    private final ProductRepository productRepository;

    @Transactional
    public void restore(UUID productId) {
        Product product = productRepository.findByIdWithLock(productId)
                .orElseThrow(ProductNotFoundException::new);
        product.restoreAuctionStock();
        productRepository.save(product);
    }
}
