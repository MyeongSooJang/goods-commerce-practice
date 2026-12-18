package com.goods.settlement.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void 음수_금액은_만들_수_없다() {
        assertThatThrownBy(() -> new Money(-1L))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 금액을_더하면_합계가_된다() {
        assertThat(new Money(1_000L).plus(new Money(500L))).isEqualTo(new Money(1_500L));
    }

    @Test
    void 금액을_빼면_차액이_된다() {
        assertThat(new Money(1_000L).minus(new Money(400L))).isEqualTo(new Money(600L));
    }

    @Test
    void 더_큰_금액을_빼면_음수라서_만들_수_없다() {
        assertThatThrownBy(() -> new Money(100L).minus(new Money(101L)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 비율만큼의_금액은_원_미만을_버린다() {
        assertThat(new Money(1_999L).percent(10)).isEqualTo(new Money(199L));
    }

    @Test
    void 금액이_0보다_커야_양수이다() {
        assertThat(new Money(1L).isPositive()).isTrue();
        assertThat(Money.ZERO.isPositive()).isFalse();
    }
}
