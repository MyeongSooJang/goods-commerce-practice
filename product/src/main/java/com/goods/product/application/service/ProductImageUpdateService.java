package com.goods.product.application.service;

import com.goods.product.application.port.ProductEventPort;
import com.goods.product.common.exception.ImageNotOwnedByProductException;
import com.goods.product.common.exception.ProductImageNotFoundException;
import com.goods.product.common.exception.ProductNotFoundException;
import com.goods.product.domain.entity.Product;
import com.goods.product.domain.entity.ProductImage;
import com.goods.product.domain.repository.ProductImageRepository;
import com.goods.product.domain.repository.ProductRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ProductImageUpdateService {

    private final ProductRepository productRepository;
    private final ProductImageRepository productImageRepository;
    private final ProductEventPort productEventPort;
    private final ProductEditGuard productEditGuard;

    public void changeThumbnail(UUID sellerId, UUID productId, UUID imageId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(ProductNotFoundException::new);

        product.validateSeller(sellerId);
        productEditGuard.validateEditable(product);

        ProductImage newThumbnail = productImageRepository.findById(imageId)
                .orElseThrow(ProductImageNotFoundException::new);

        if (!newThumbnail.getProductId().equals(productId)) {
            throw new ImageNotOwnedByProductException();
        }

        productImageRepository.findThumbnailByProductId(productId)
                .ifPresent(current -> {
                    current.unmarkThumbnail();
                    productImageRepository.save(current);
                });

        newThumbnail.markAsThumbnail();
        productImageRepository.save(newThumbnail);

        productEventPort.announceProductUpdated(product);
        productEventPort.announceThumbnailChanged(productId, newThumbnail.getS3Key());

        log.info("Thumbnail changed: productId={}, imageId={}", productId, imageId);
    }
}
