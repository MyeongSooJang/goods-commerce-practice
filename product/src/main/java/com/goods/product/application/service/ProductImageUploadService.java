package com.goods.product.application.service;

import com.goods.product.application.dto.ProductImageResult;
import com.goods.product.application.port.ProductEventPort;
import com.goods.product.common.exception.ProductNotFoundException;
import com.goods.product.domain.entity.Product;
import com.goods.product.domain.entity.ProductImage;
import com.goods.product.domain.repository.FileStorageRepository;
import com.goods.product.domain.repository.ProductImageRepository;
import com.goods.product.domain.repository.ProductRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProductImageUploadService {

    private final ProductRepository productRepository;
    private final ProductImageRepository productImageRepository;
    private final FileStorageRepository fileStorageRepository;
    private final ProductEventPort productEventPort;
    private final ProductEditGuard productEditGuard;

    /**
     * 상품 이미지 업로드
     *
     * @param sellerId 판매자 ID
     * @param productId 상품 ID
     * @param file 업로드할 이미지 파일
     * @param sortOrder 정렬 순서
     * @param isThumbnail 썸네일 여부
     * @return 업로드된 이미지 정보
     */
    @Transactional
    public ProductImageResult uploadImage(
            UUID sellerId,
            UUID productId,
            MultipartFile file,
            Integer sortOrder,
            Boolean isThumbnail
    ) {
        Product product = productRepository.findById(productId)
                .orElseThrow(ProductNotFoundException::new);
        if (product == null) {
            throw new IllegalArgumentException("상품을 찾을 수 없습니다: " + productId);
        }

        product.validateSeller(sellerId);

        if (product.isDeleted()) {
            throw new IllegalArgumentException("삭제된 상품에는 이미지를 추가할 수 없습니다");
        }

        productEditGuard.validateEditable(product);

        if (Boolean.TRUE.equals(isThumbnail)) {
            Optional<ProductImage> existingThumbnail = productImageRepository.findThumbnailByProductId(productId);
            existingThumbnail.ifPresent(ProductImage::unmarkThumbnail);
        }

        String s3Key = fileStorageRepository.uploadImage(file);
        log.info("Image uploaded to S3: productId={}, s3Key={}", productId, s3Key);

        ProductImage productImage = ProductImage.create(
                UUID.randomUUID(),
                productId,
                s3Key,
                sortOrder,
                Boolean.TRUE.equals(isThumbnail),
                LocalDateTime.now()
        );

        ProductImage savedImage = productImageRepository.save(productImage);
        log.info("ProductImage saved: imageId={}", savedImage.getImageId());

        productEventPort.announceProductUpdated(product);
        if (savedImage.isThumbnail()) {
            productEventPort.announceThumbnailChanged(productId, savedImage.getS3Key());
        }

        return ProductImageResult.from(savedImage);
    }
}
