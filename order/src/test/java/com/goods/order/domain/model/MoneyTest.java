package com.goods.order.domain.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MoneyTest {

    @Test
    void 금액을_더하면_합계가_된다() {
        assertThat(new Money(1_000).plus(new Money(500))).isEqualTo(new Money(1_500));
    }

    @Test
    void 단가에_수량을_곱하면_합계_금액이_된다() {
        assertThat(new Money(6_500).times(2)).isEqualTo(new Money(13_000));
    }

    @Test
    void 음수_금액은_만들_수_없다() {
        assertThatThrownBy(() -> new Money(-1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 더한_금액이_long_범위를_넘으면_계산하지_않는다() {
        assertThatThrownBy(() -> new Money(Long.MAX_VALUE).plus(new Money(1)))
                .isInstanceOf(ArithmeticException.class);
    }

    @Test
    void 곱한_금액이_long_범위를_넘으면_계산하지_않는다() {
        assertThatThrownBy(() -> new Money(Long.MAX_VALUE).times(2))
                .isInstanceOf(ArithmeticException.class);
    }
}
