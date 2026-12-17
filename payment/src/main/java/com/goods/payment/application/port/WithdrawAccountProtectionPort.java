package com.goods.payment.application.port;

import com.goods.payment.domain.model.BankAccount;
import com.goods.payment.domain.model.ProtectedBankAccount;

public interface WithdrawAccountProtectionPort {

    ProtectedBankAccount protect(BankAccount bankAccount);

    BankAccount reveal(ProtectedBankAccount protectedAccount);
}
