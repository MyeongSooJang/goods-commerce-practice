package com.goods.ai.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MoneyTest {

    @Test
    void 음수_금액은_만들_수_없다() {
        assertThatThrownBy(() -> new Money(-1))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("금액은 음수일 수 없습니다.");
    }

    @ParameterizedTest
    @CsvSource({"9, 5, 9", "10, 5, 11", "72000, 8, 77760"})
    void 비율로_올린_금액의_소수점은_반올림한다(long amount, int percent, long expected) {
        assertThat(new Money(amount).raiseByPercent(percent)).isEqualTo(new Money(expected));
    }

    @ParameterizedTest
    @CsvSource({"75000, 75000", "75001, 76000", "75999, 76000"})
    void 단위에_맞지_않는_금액은_다음_단위로_올린다(long amount, long expected) {
        assertThat(new Money(amount).roundUpTo(new Money(1_000))).isEqualTo(new Money(expected));
    }

    @Test
    void 범위를_넘는_계산은_잘못된_금액_대신_예외가_된다() {
        assertThatThrownBy(() -> new Money(Long.MAX_VALUE).raiseByPercent(5))
                .isInstanceOf(ArithmeticException.class);
    }
}
