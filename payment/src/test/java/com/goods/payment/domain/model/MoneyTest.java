package com.goods.payment.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Money 테스트")
class MoneyTest {

    @Test
    void 금액을_더하면_합계가_된다() {
        assertThat(new Money(1_000).plus(new Money(500))).isEqualTo(new Money(1_500));
    }

    @Test
    void 금액을_빼면_차액이_된다() {
        assertThat(new Money(1_000).minus(new Money(400))).isEqualTo(new Money(600));
    }

    @Test
    void 같은_금액을_빼면_영원이_된다() {
        assertThat(new Money(1_000).minus(new Money(1_000))).isEqualTo(Money.ZERO);
    }

    @Test
    void 빼서_음수가_되는_금액은_만들_수_없다() {
        assertThatThrownBy(() -> new Money(1_000).minus(new Money(1_001)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 음수_금액은_만들_수_없다() {
        assertThatThrownBy(() -> new Money(-1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 더한_금액이_long_범위를_넘으면_계산하지_않는다() {
        assertThatThrownBy(() -> new Money(Long.MAX_VALUE).plus(new Money(1)))
                .isInstanceOf(ArithmeticException.class);
    }

    @Test
    void 적은_금액은_많은_금액에_충분하지_않다() {
        assertThat(new Money(999).isEnough(new Money(1_000))).isFalse();
    }

    @Test
    void 같은_금액이면_충분하다() {
        assertThat(new Money(1_000).isEnough(new Money(1_000))).isTrue();
    }

    @Test
    void 영원은_양수가_아니다() {
        assertThat(Money.ZERO.isPositive()).isFalse();
    }

    @Test
    void 일원은_양수다() {
        assertThat(new Money(1).isPositive()).isTrue();
    }
}
