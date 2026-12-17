package com.goods.payment.domain.model;

import com.goods.payment.domain.enumtype.BankCode;

/**
 * 저장할 수 있게 보호한 출금 계좌다. 계좌번호와 예금주는 암호문이고, 화면에는 마스킹한 계좌번호만 보여 준다.
 */
public record ProtectedBankAccount(
        BankCode bankCode,
        String encryptedBankAccount,
        String encryptedAccountHolder,
        String maskedBankAccount
) {
}
