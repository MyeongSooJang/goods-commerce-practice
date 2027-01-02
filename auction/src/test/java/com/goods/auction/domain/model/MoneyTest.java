package com.goods.auction.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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
    void 음수_금액은_만들_수_없다() {
        assertThatThrownBy(() -> new Money(-1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 빼서_음수가_되는_금액은_만들_수_없다() {
        assertThatThrownBy(() -> new Money(1_000).minus(new Money(1_001)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 더한_금액이_long_범위를_넘으면_계산하지_않는다() {
        assertThatThrownBy(() -> new Money(Long.MAX_VALUE).plus(new Money(1)))
                .isInstanceOf(ArithmeticException.class);
    }

    @ParameterizedTest
    @CsvSource({"11000, 1100", "104, 10", "105, 11"})
    void 비율_금액은_원_단위로_반올림한다(long amount, long expected) {
        assertThat(new Money(amount).percent(10)).isEqualTo(new Money(expected));
    }

    @ParameterizedTest
    @CsvSource({"0, false", "1, true"})
    void 영원보다_커야_양수다(long amount, boolean expected) {
        assertThat(new Money(amount).isPositive()).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"999, true, false", "1000, false, false", "1001, false, true"})
    void 같은_금액은_크지도_작지도_않다(long amount, boolean less, boolean greater) {
        Money money = new Money(amount);

        assertThat(money.isLessThan(new Money(1_000))).isEqualTo(less);
        assertThat(money.isGreaterThan(new Money(1_000))).isEqualTo(greater);
    }

    @ParameterizedTest
    @CsvSource({"1500, true", "1501, false"})
    void 단위로_나누어떨어져야_배수다(long amount, boolean expected) {
        assertThat(new Money(amount).isMultipleOf(new Money(500))).isEqualTo(expected);
    }
}
