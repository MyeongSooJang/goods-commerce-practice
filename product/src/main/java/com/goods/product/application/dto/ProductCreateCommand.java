package com.goods.product.application.dto;

import com.goods.product.domain.enumtype.ProductType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.util.UUID;

/** 상품 등록 입력. Controller가 multipart의 productData JSON 파트를 그대로 이 타입으로 읽는다. */
public record ProductCreateCommand(
        @NotBlank(message = "상품명은 필수입니다")
        String title,

        String description,

        @NotNull(message = "가격은 필수입니다")
        @Positive(message = "가격은 0보다 커야 합니다")
        BigDecimal price,

        @NotNull
        @PositiveOrZero
        Integer stockQuantity,

        @NotNull UUID categoryId,

        ProductType type
) {
}
