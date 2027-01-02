package com.goods.product.presentation.controller;

import com.goods.common.security.auth.annotation.CurrentMember;
import com.goods.common.security.auth.dto.AuthenticatedMember;
import com.goods.product.application.dto.ProductImageResult;
import com.goods.product.application.service.ProductImageDeleteService;
import com.goods.product.application.service.ProductImageUpdateService;
import com.goods.product.application.service.ProductImageUploadService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 상품 이미지 API Controller
 */
@Tag(name = "Product Image", description = "상품 이미지 관리 API")
@Slf4j
@RestController
@RequestMapping("/api/products/{productId}/images")
@RequiredArgsConstructor
public class ProductImageController {

    private final ProductImageUploadService productImageUploadService;
    private final ProductImageUpdateService productImageUpdateService;
    private final ProductImageDeleteService productImageDeleteService;

    @Operation(
            summary = "상품 이미지 추가 업로드",
            description = "기존 상품에 이미지를 추가로 업로드합니다.",
            responses = {
                    @ApiResponse(responseCode = "201", description = "이미지 업로드 성공",
                            content = @Content(schema = @Schema(implementation = ProductImageResult.class))),
                    @ApiResponse(responseCode = "400", description = "잘못된 요청"),
                    @ApiResponse(responseCode = "403", description = "본인 상품이 아님"),
                    @ApiResponse(responseCode = "404", description = "상품을 찾을 수 없음")
            }
    )
    @PostMapping
    public ResponseEntity<ProductImageResult> uploadImage(
            @Parameter(hidden = true) @CurrentMember AuthenticatedMember authenticatedMember,
            @Parameter(description = "상품 ID", required = true)
            @PathVariable UUID productId,
            @Parameter(description = "업로드할 이미지 파일", required = true)
            @RequestParam("file") MultipartFile file,
            @Parameter(description = "정렬 순서", example = "0")
            @RequestParam(value = "sortOrder", defaultValue = "0") Integer sortOrder,
            @Parameter(description = "썸네일 여부", example = "false")
            @RequestParam(value = "isThumbnail", defaultValue = "false") Boolean isThumbnail
    ) {
        log.info("Upload image request: productId={}, sortOrder={}, isThumbnail={}",
                productId, sortOrder, isThumbnail);

        ProductImageResult response = productImageUploadService.uploadImage(
                authenticatedMember.memberId(),
                productId,
                file,
                sortOrder,
                isThumbnail
        );

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Operation(
            summary = "썸네일 이미지 변경",
            description = "지정한 이미지를 썸네일로 변경합니다. 기존 썸네일은 자동으로 해제됩니다.",
            responses = {
                    @ApiResponse(responseCode = "204", description = "썸네일 변경 성공"),
                    @ApiResponse(responseCode = "400", description = "잘못된 요청"),
                    @ApiResponse(responseCode = "403", description = "본인 상품이 아님"),
                    @ApiResponse(responseCode = "404", description = "상품 또는 이미지를 찾을 수 없음")
            }
    )
    @PatchMapping("/{imageId}/thumbnail")
    public ResponseEntity<Void> changeThumbnail(
            @Parameter(hidden = true) @CurrentMember AuthenticatedMember authenticatedMember,
            @Parameter(description = "상품 ID", required = true)
            @PathVariable UUID productId,
            @Parameter(description = "썸네일로 지정할 이미지 ID", required = true)
            @PathVariable UUID imageId
    ) {
        log.info("Change thumbnail request: productId={}, imageId={}", productId, imageId);

        productImageUpdateService.changeThumbnail(authenticatedMember.memberId(), productId, imageId);

        return ResponseEntity.noContent().build();
    }

    @Operation(
            summary = "상품 이미지 삭제",
            description = "상품 이미지를 삭제합니다. 썸네일 이미지 삭제 시 남은 이미지 중 첫 번째가 자동으로 썸네일로 지정됩니다.",
            responses = {
                    @ApiResponse(responseCode = "204", description = "이미지 삭제 성공"),
                    @ApiResponse(responseCode = "400", description = "잘못된 요청"),
                    @ApiResponse(responseCode = "403", description = "본인 상품이 아님"),
                    @ApiResponse(responseCode = "404", description = "상품 또는 이미지를 찾을 수 없음")
            }
    )
    @DeleteMapping("/{imageId}")
    public ResponseEntity<Void> deleteImage(
            @Parameter(hidden = true) @CurrentMember AuthenticatedMember authenticatedMember,
            @Parameter(description = "상품 ID", required = true)
            @PathVariable UUID productId,
            @Parameter(description = "이미지 ID", required = true)
            @PathVariable UUID imageId
    ) {
        log.info("Delete image request: productId={}, imageId={}", productId, imageId);

        productImageDeleteService.deleteImage(authenticatedMember.memberId(), productId, imageId);

        return ResponseEntity.noContent().build();
    }
}
