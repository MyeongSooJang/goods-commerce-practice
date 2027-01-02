package com.goods.product.presentation.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ProductConvertRequest(
        @NotNull(message = "판매가는 필수입니다")
        @Positive(message = "판매가는 0보다 커야 합니다")
        Long price
) {
}
