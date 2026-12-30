package com.goods.payment.presentation.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * 충전 요청 생성 API의 입력 DTO다.
 */
public record ChargeCreateRequest(
        @NotNull(message = "금액은 필수입니다.")
        @Positive(message = "금액은 최소 1원 이상이어야 합니다.")
        Long amount
) {
}
