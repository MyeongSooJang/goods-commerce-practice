package com.goods.payment.domain.enumtype;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class WithdrawStatusTest {

    @ParameterizedTest
    @CsvSource({
            "REQUESTED, true",
            "PROCESSING, true",
            "COMPLETED, false",
            "FAILED, false"
    })
    void 요청과_송금_대기_상태만_진행_중이다(WithdrawStatus status, boolean expected) {
        assertThat(status.isInProgress()).isEqualTo(expected);
    }
}
