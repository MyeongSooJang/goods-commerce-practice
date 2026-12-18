package com.goods.payment.domain.model;

import com.goods.payment.domain.enumtype.BankCode;
import com.goods.payment.common.exception.InvalidWithdrawAccountException;

/**
 * 출금받을 계좌다. 계좌번호에서 하이픈과 공백을 빼고, 예금주 앞뒤 공백을 지운 값으로 만들어진다.
 */
public record BankAccount(BankCode bankCode, String number, String holder) {

    private static final String NUMBER_PATTERN = "\\d{6,20}";
    private static final int SHORT_NUMBER_MAX_LENGTH = 8;

    public BankAccount {
        if (bankCode == null) {
            throw new InvalidWithdrawAccountException("은행은 필수입니다.");
        }
        if (number == null || number.isBlank()) {
            throw new InvalidWithdrawAccountException("출금 계좌번호는 필수입니다.");
        }
        if (holder == null || holder.isBlank()) {
            throw new InvalidWithdrawAccountException("예금주는 필수입니다.");
        }
        number = number.trim().replace("-", "").replace(" ", "");
        if (!number.matches(NUMBER_PATTERN)) {
            throw new InvalidWithdrawAccountException("출금 계좌번호는 숫자만 입력할 수 있으며 6자 이상 20자 이하여야 합니다.");
        }
        holder = holder.trim();
    }

    /**
     * 화면에 보여 줄 계좌번호다. 8자리 이하는 앞 2자리와 뒤 2자리만(12****78), 그보다 길면 앞 3자리와 뒤 4자리만(123-****-6789) 남긴다.
     */
    public String maskNumber() {
        int length = number.length();
        if (length <= SHORT_NUMBER_MAX_LENGTH) {
            return number.substring(0, 2) + "****" + number.substring(length - 2);
        }
        return number.substring(0, 3) + "-****-" + number.substring(length - 4);
    }
}
