package com.goods.payment.presentation.dto.response;

import com.goods.payment.domain.enumtype.BankCode;
import com.goods.payment.domain.model.BankAccount;

public record WithdrawAccountResponse(
        BankCode bankCode,
        String bankAccount,
        String accountHolder
) {

    public WithdrawAccountResponse(BankAccount account) {
        this(account.bankCode(), account.number(), account.holder());
    }
}
