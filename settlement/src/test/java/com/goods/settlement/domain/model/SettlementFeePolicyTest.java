package com.goods.settlement.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SettlementFeePolicyTest {

    @ParameterizedTest
    @CsvSource({
            "10000, 1000",
            "1234, 123",
            "9, 0",
            "10, 1"
    })
    void 수수료는_정산_대상_금액의_10퍼센트에서_원_미만을_버린다(long grossAmount, long expectedFee) {
        BigDecimal fee = SettlementFeePolicy.calculateFee(BigDecimal.valueOf(grossAmount));

        assertThat(fee).isEqualByComparingTo(BigDecimal.valueOf(expectedFee));
    }
}
