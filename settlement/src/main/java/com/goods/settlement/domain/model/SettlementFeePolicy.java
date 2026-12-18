package com.goods.settlement.domain.model;

import java.math.BigDecimal;

public final class SettlementFeePolicy {

    private static final BigDecimal FEE_RATE_PERCENT = BigDecimal.valueOf(10);
    private static final BigDecimal HUNDRED_PERCENT = BigDecimal.valueOf(100);

    private SettlementFeePolicy() {
    }

    public static BigDecimal calculateFee(BigDecimal grossAmount) {
        return grossAmount.multiply(FEE_RATE_PERCENT).divideToIntegralValue(HUNDRED_PERCENT);
    }
}
