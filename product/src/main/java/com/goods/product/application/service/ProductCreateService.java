package com.goods.product.application.service;

import com.goods.product.domain.entity.Product;
import com.goods.product.domain.entity.ProductImage;
import com.goods.product.domain.repository.CategoryRepository;
import com.goods.product.domain.repository.ProductImageRepository;
import com.goods.product.domain.repository.ProductRepository;
import com.goods.product.domain.repository.FileStorageRepository;
import com.goods.product.infrastructure.messaging.kafka.ProductOutboxEventService;
import com.goods.product.presentation.dto.request.ProductCreateRequest;
import com.goods.product.presentation.dto.response.ProductResponse;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ProductCreateService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final ProductImageRepository productImageRepository;
    private final FileStorageRepository fileStorageRepository;
    private final ProductOutboxEventService productOutboxEventService;

    /**
     * 상품 생성 (이미지 포함)
     *
     * @param sellerId 판매자 ID
     * @param request 상품 생성 요청
     * @param images 업로드할 이미지 파일 배열 (선택사항)
     * @param thumbnailIndex 썸네일로 사용할 이미지 인덱스 (기본값: 0)
     * @return 생성된 상품 정보 (이미지 포함)
     */
    public ProductResponse createProduct(
            String sellerId,
            ProductCreateRequest request,
            MultipartFile[] images,
            Integer thumbnailIndex
    ) {
        Product product = Product.create(
                sellerId,
                request.title(),
                request.description(),
                request.price(),
                request.stockQuantity(),
                categoryRepository.findById(request.categoryId()),
                request.type()
        );

        Product savedProduct = productRepository.save(product);
        log.info("Product created: productId={}", savedProduct.getProductId());

        List<ProductImage> savedImages = uploadImages(savedProduct.getProductId(), images, thumbnailIndex);

        productOutboxEventService.saveCreatedEvent(savedProduct);

        // Presigned URL 생성하여 응답 생성
        return buildProductResponse(savedProduct, savedImages);
    }

    /**
     * ProductResponse 생성 (Presigned URL 포함)
     */
    private ProductResponse buildProductResponse(Product product, List<ProductImage> images) {
        List<com.goods.product.presentation.dto.response.ProductImageResponse> imageResponses = images.stream()
                .map(image -> {
                    String presignedUrl = fileStorageRepository.generatePresignedUrl(image.getS3Key());
                    return com.goods.product.presentation.dto.response.ProductImageResponse.from(image, presignedUrl);
                })
                .toList();

        return new ProductResponse(
                product.getProductId(),
                product.getSellerId(),
                product.getTitle(),
                product.getDescription(),
                product.getPrice(),
                product.getStockQuantity(),
                product.getStatus(),
                product.getType(),
                product.getCategory().getCategoryId(),
                product.getCategory().getName(),
                product.getCreatedAt(),
                imageResponses
        );
    }

    /**
     * 이미지 업로드 및 저장
     * S3 업로드 실패 시 이미 업로드된 파일 정리
     */
    private List<ProductImage> uploadImages(UUID productId, MultipartFile[] images, Integer thumbnailIndex) {
        List<ProductImage> savedImages = new ArrayList<>();
        List<String> uploadedS3Keys = new ArrayList<>();

        try {
            for (int i = 0; i < images.length; i++) {
                MultipartFile file = images[i];

                String s3Key = fileStorageRepository.uploadImage(file);
                uploadedS3Keys.add(s3Key);  // 성공한 키 저장
                log.info("Image uploaded to S3: productId={}, s3Key={}, index={}", productId, s3Key, i);

                boolean isThumbnail = (i == thumbnailIndex);
                ProductImage productImage = ProductImage.create(
                        UUID.randomUUID(),
                        productId,
                        s3Key,
                        i,  // sortOrder는 배열 인덱스로 설정
                        isThumbnail,
                        LocalDateTime.now()
                );

                ProductImage savedImage = productImageRepository.save(productImage);
                savedImages.add(savedImage);

                log.info("ProductImage saved: imageId={}, isThumbnail={}", savedImage.getImageId(), isThumbnail);
            }

        } catch (Exception e) {
            // 에러 발생 시 S3에 업로드된 파일들 정리
            log.error("Failed to upload images, cleaning up S3. productId={}, uploadedCount={}",
                    productId, uploadedS3Keys.size(), e);
            cleanupS3Images(uploadedS3Keys);

            throw new RuntimeException("이미지 업로드 중 오류가 발생했습니다", e);
        }

        return savedImages;
    }

    private void cleanupS3Images(List<String> s3Keys) {
        for (String s3Key : s3Keys) {
            try {
                fileStorageRepository.deleteImage(s3Key);
                log.info("Cleaned up S3 image: {}", s3Key);
            } catch (Exception e) {
                log.error("Failed to cleanup S3 image: {}", s3Key, e);
            }
        }
    }
}
