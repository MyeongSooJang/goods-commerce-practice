package com.goods.payment.presentation.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record WithdrawCreateRequest(
        @NotNull(message = "금액은 필수입니다.")
        @Positive(message = "금액은 0보다 커야 합니다.")
        Long amount,
        @NotBlank(message = "계좌번호는 필수입니다.")
        String bankAccount,
        @NotBlank(message = "예금주는 필수입니다.")
        String accountHolder
) {
}
