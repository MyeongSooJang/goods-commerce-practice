package com.goods.payment.presentation.dto.request;

import jakarta.validation.constraints.NotBlank;

public record WithdrawFailRequest(
        @NotBlank(message = "실패 사유는 필수입니다.")
        String failureReason
) {
}
