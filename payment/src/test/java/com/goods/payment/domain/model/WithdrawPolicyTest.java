package com.goods.payment.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.payment.common.exception.ErrorCode;
import com.goods.payment.common.exception.WithdrawAmountBelowMinimumException;
import org.junit.jupiter.api.Test;

class WithdrawPolicyTest {

    @Test
    void 최소_출금액_5000원은_출금할_수_있다() {
        assertThatCode(() -> WithdrawPolicy.validateAmount(new Money(5_000L)))
                .doesNotThrowAnyException();
    }

    @Test
    void 최소_출금액보다_1원_적으면_출금할_수_없다() {
        assertThatThrownBy(() -> WithdrawPolicy.validateAmount(new Money(4_999L)))
                .isInstanceOf(WithdrawAmountBelowMinimumException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.WITHDRAW_AMOUNT_BELOW_MINIMUM);
    }

    @Test
    void 출금_수수료는_1000원이다() {
        assertThat(WithdrawPolicy.calculateFee()).isEqualTo(new Money(1_000L));
    }
}
