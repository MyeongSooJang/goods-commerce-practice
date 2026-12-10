package com.goods.product.application.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** 주문 가능 여부를 확인하고 재고를 차감할 상품 한 건. Controller가 요청 본문의 배열 원소로 그대로 받는다. */
public record ProductCheckCommand(
    @NotNull(message = "상품 ID는 필수입니다")
    UUID productId,

    @NotNull(message = "수량은 필수입니다")
    @Min(value = 1, message = "수량은 최소 1개 이상이어야 합니다")
    Integer quantity
) {
}
