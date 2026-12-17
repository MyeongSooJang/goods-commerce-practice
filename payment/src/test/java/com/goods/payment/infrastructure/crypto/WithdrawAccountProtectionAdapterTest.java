package com.goods.payment.infrastructure.crypto;

import static org.assertj.core.api.Assertions.assertThat;

import com.goods.payment.domain.enumtype.BankCode;
import com.goods.payment.domain.model.BankAccount;
import com.goods.payment.domain.model.ProtectedBankAccount;
import com.goods.payment.infrastructure.config.WithdrawCryptoProperties;
import org.junit.jupiter.api.Test;

class WithdrawAccountProtectionAdapterTest {

    private final WithdrawAccountProtectionAdapter adapter =
            new WithdrawAccountProtectionAdapter(new WithdrawCryptoProperties("test-secret-key"));

    @Test
    void 계좌를_보호하면_계좌번호와_예금주는_암호문이_되고_마스킹한_번호를_함께_담는다() {
        BankAccount bankAccount = new BankAccount(BankCode.KB, "1234567890", "홍길동");

        ProtectedBankAccount protectedAccount = adapter.protect(bankAccount);

        assertThat(protectedAccount.bankCode()).isEqualTo(BankCode.KB);
        assertThat(protectedAccount.encryptedBankAccount()).doesNotContain("1234567890");
        assertThat(protectedAccount.encryptedAccountHolder()).doesNotContain("홍길동");
        assertThat(protectedAccount.maskedBankAccount()).isEqualTo(bankAccount.maskNumber());
    }

    @Test
    void 보호한_계좌를_복원하면_원래_계좌가_된다() {
        BankAccount bankAccount = new BankAccount(BankCode.KB, "1234567890", "홍길동");

        BankAccount revealed = adapter.reveal(adapter.protect(bankAccount));

        assertThat(revealed).isEqualTo(bankAccount);
    }
}
