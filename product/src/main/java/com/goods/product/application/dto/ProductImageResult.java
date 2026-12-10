package com.goods.product.application.dto;

import com.goods.product.domain.entity.ProductImage;
import java.time.LocalDateTime;
import java.util.UUID;

/** 상품 이미지 조회 결과. Controller가 응답 본문으로 그대로 쓴다. */
public record ProductImageResult(
        UUID imageId,
        String s3Key,
        String presignedUrl,
        Integer sortOrder,
        Boolean isThumbnail,
        LocalDateTime createdAt
) {
    public static ProductImageResult from(ProductImage image) {
        return new ProductImageResult(
                image.getImageId(),
                image.getS3Key(),
                null,  // presignedUrl은 서비스에서 생성
                image.getSortOrder(),
                image.isThumbnail(),
                image.getCreatedAt()
        );
    }

    public static ProductImageResult from(ProductImage image, String presignedUrl) {
        return new ProductImageResult(
                image.getImageId(),
                image.getS3Key(),
                presignedUrl,
                image.getSortOrder(),
                image.isThumbnail(),
                image.getCreatedAt()
        );
    }

    public static ProductImageResult ofThumbnail(String s3Key, String presignedUrl) {
        return new ProductImageResult(null, s3Key, presignedUrl, 0, true, null);
    }
}
