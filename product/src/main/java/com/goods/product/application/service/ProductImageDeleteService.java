package com.goods.product.application.service;

import com.goods.product.application.port.ProductEventPort;
import com.goods.product.common.exception.ImageNotOwnedByProductException;
import com.goods.product.common.exception.ProductImageNotFoundException;
import com.goods.product.common.exception.ProductNotFoundException;
import com.goods.product.domain.entity.Product;
import com.goods.product.domain.entity.ProductImage;
import com.goods.product.domain.repository.FileStorageRepository;
import com.goods.product.domain.repository.ProductImageRepository;
import com.goods.product.domain.repository.ProductRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ProductImageDeleteService {

    private final ProductRepository productRepository;
    private final ProductImageRepository productImageRepository;
    private final FileStorageRepository fileStorageRepository;
    private final ProductEventPort productEventPort;
    private final ProductEditGuard productEditGuard;

    /**
     * 상품 이미지 삭제
     * 썸네일 이미지 삭제 시 남은 이미지 중 첫 번째를 썸네일로 자동 지정
     *
     * @param sellerId  판매자 ID
     * @param productId 상품 ID
     * @param imageId   이미지 ID
     */
    public void deleteImage(UUID sellerId, UUID productId, UUID imageId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(ProductNotFoundException::new);

        product.validateSeller(sellerId);
        productEditGuard.validateEditable(product);

        ProductImage image = productImageRepository.findById(imageId)
                .orElseThrow(ProductImageNotFoundException::new);

        validateSameProductId(productId, image);

        boolean wasThumbnail = image.isThumbnail();

        try {
            fileStorageRepository.deleteImage(image.getS3Key());
            log.info("S3 image deleted: s3Key={}", image.getS3Key());
        } catch (Exception e) {
            log.error("Failed to delete S3 image: s3Key={}", image.getS3Key(), e);
        }

        productImageRepository.deleteById(imageId);
        log.info("ProductImage deleted: imageId={}, productId={}", imageId, productId);

        if (wasThumbnail) {
            reassignThumbnail(productId);
        }
    }

    private static void validateSameProductId(UUID productId, ProductImage image) {
        if (!image.getProductId().equals(productId)) {
            throw new ImageNotOwnedByProductException();
        }
    }

    private void reassignThumbnail(UUID productId) {
        List<ProductImage> remainingImages = productImageRepository.findByProductId(productId);

        if (!remainingImages.isEmpty()) {
            ProductImage firstImage = remainingImages.getFirst();
            firstImage.markAsThumbnail();
            productImageRepository.save(firstImage);
            productEventPort.announceThumbnailChanged(productId, firstImage.getS3Key());
            log.info("Thumbnail reassigned: imageId={}, productId={}", firstImage.getImageId(), productId);
        } else {
            productEventPort.announceThumbnailChanged(productId, "");
            log.info("No images left for product: productId={}", productId);
        }
    }
}
