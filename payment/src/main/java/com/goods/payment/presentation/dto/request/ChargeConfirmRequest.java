package com.goods.payment.presentation.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.UUID;

/**
 * 충전 확인 API의 입력 DTO다.
 * PG 확인 결과와 charge 요청 정보를 함께 담는다.
 */
public record ChargeConfirmRequest(
        @NotNull(message = "충전 ID는 필수입니다.")
        UUID chargeId,
        @NotBlank(message = "paymentKey는 필수입니다.")
        String paymentKey,
        @NotBlank(message = "주문 ID는 필수입니다.")
        String orderId,
        @NotNull(message = "금액은 필수입니다.")
        @Positive(message = "금액은 최소 1원 이상이어야 합니다.")
        Long amount
) {
}
