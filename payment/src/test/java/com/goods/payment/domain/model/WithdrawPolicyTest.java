package com.goods.payment.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.payment.common.exception.ErrorCode;
import com.goods.payment.common.exception.WithdrawAmountBelowMinimumException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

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

    @ParameterizedTest
    @ValueSource(longs = {5_000L, 1_000_000L})
    void 출금_수수료는_금액과_관계없이_1000원이다(long amount) {
        assertThat(WithdrawPolicy.calculateFee(new Money(amount))).isEqualTo(new Money(1_000L));
    }
}
