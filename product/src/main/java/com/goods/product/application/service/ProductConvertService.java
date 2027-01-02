package com.goods.product.application.service;

import com.goods.product.application.dto.ProductResult;
import com.goods.product.application.port.AuctionPort;
import com.goods.product.application.port.ProductEventPort;
import com.goods.product.common.exception.ProductNotFoundException;
import com.goods.product.domain.entity.Product;
import com.goods.product.domain.model.Money;
import com.goods.product.domain.repository.ProductRepository;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ProductConvertService {

    private final ProductRepository productRepository;
    private final AuctionPort auctionPort;
    private final ProductEventPort productEventPort;

    @Transactional
    public ProductResult convertToGeneral(UUID sellerId, UUID productId, long price) {
        Product product = productRepository.findByIdWithLock(productId)
                .orElseThrow(ProductNotFoundException::new);
        product.validateSeller(sellerId);
        product.validateConvertTarget();
        auctionPort.findAuctionStatus(productId).validateConvertible();

        product.convertToGeneral(new Money(price), LocalDateTime.now());
        Product saved = productRepository.save(product);
        productEventPort.announceProductUpdated(saved);
        return ProductResult.from(saved);
    }
}
