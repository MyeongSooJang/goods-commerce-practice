package com.goods.payment.application.dto;

import com.goods.payment.common.exception.InvalidWithdrawRequestException;
import com.goods.payment.domain.enumtype.BankCode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * 출금 요청 입력이다. Controller가 요청 본문으로 그대로 받는다. 요청한 회원은 인증 정보에서 따로 받는다.
 */
public record WithdrawCommand(
        @NotNull(message = "금액은 필수입니다.")
        @Positive(message = "금액은 0보다 커야 합니다.")
        Long amount,
        @NotNull(message = "은행은 필수입니다.")
        BankCode bankCode,
        @NotBlank(message = "계좌번호는 필수입니다.")
        String bankAccount,
        @NotBlank(message = "예금주는 필수입니다.")
        String accountHolder
) {

    public WithdrawCommand {
        if (amount == null) {
            throw new InvalidWithdrawRequestException("금액은 필수입니다.");
        }
        if (bankCode == null) {
            throw new InvalidWithdrawRequestException("은행은 필수입니다.");
        }
        if (bankAccount == null) {
            throw new InvalidWithdrawRequestException("계좌번호는 필수입니다.");
        }
        if (accountHolder == null) {
            throw new InvalidWithdrawRequestException("예금주는 필수입니다.");
        }
    }
}
