package com.goods.payment.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.payment.domain.enumtype.BankCode;
import com.goods.payment.common.exception.ErrorCode;
import com.goods.payment.common.exception.InvalidWithdrawAccountException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class BankAccountTest {

    @Test
    void 계좌번호의_하이픈과_공백을_빼고_예금주_앞뒤_공백을_지운다() {
        // when
        BankAccount bankAccount = new BankAccount(BankCode.KB, " 123-456 789 ", "  홍길동 ");

        // then
        assertThat(bankAccount.number()).isEqualTo("123456789");
        assertThat(bankAccount.holder()).isEqualTo("홍길동");
    }

    @ParameterizedTest
    @ValueSource(strings = {"123456", "12345678901234567890"})
    void 계좌번호는_6자리부터_20자리까지_만들_수_있다(String number) {
        // when
        BankAccount bankAccount = new BankAccount(BankCode.KB, number, "홍길동");

        // then
        assertThat(bankAccount.number()).isEqualTo(number);
    }

    @ParameterizedTest
    @CsvSource({
            "123456, 12****56",
            "12345678, 12****78",
            "123456789, 123-****-6789",
            "12345678901234567890, 123-****-7890"
    })
    void 계좌번호는_8자리까지_앞뒤_2자리만_그보다_길면_앞_3자리와_뒤_4자리만_보여_준다(String number, String masked) {
        // given
        BankAccount bankAccount = new BankAccount(BankCode.KB, number, "홍길동");

        // when & then
        assertThat(bankAccount.maskNumber()).isEqualTo(masked);
    }

    @ParameterizedTest
    @ValueSource(strings = {"12345", "123456789012345678901", "1234-56ab"})
    void 숫자가_아니거나_자릿수를_벗어난_계좌번호는_거절한다(String number) {
        assertThatThrownBy(() -> new BankAccount(BankCode.KB, number, "홍길동"))
                .isInstanceOf(InvalidWithdrawAccountException.class)
                .hasMessage("출금 계좌번호는 숫자만 입력할 수 있으며 6자 이상 20자 이하여야 합니다.")
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_WITHDRAW_ACCOUNT);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void 계좌번호가_비어_있으면_거절한다(String number) {
        assertThatThrownBy(() -> new BankAccount(BankCode.KB, number, "홍길동"))
                .isInstanceOf(InvalidWithdrawAccountException.class)
                .hasMessage("출금 계좌번호는 필수입니다.");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void 예금주가_비어_있으면_거절한다(String holder) {
        assertThatThrownBy(() -> new BankAccount(BankCode.KB, "123456789", holder))
                .isInstanceOf(InvalidWithdrawAccountException.class)
                .hasMessage("예금주는 필수입니다.");
    }

    @Test
    void 은행이_없으면_계좌를_만들_수_없다() {
        assertThatThrownBy(() -> new BankAccount(null, "123456789", "홍길동"))
                .isInstanceOf(InvalidWithdrawAccountException.class)
                .hasMessage("은행은 필수입니다.");
    }
}
