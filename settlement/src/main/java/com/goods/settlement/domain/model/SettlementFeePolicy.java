package com.goods.settlement.domain.model;

public final class SettlementFeePolicy {

    private static final long FEE_RATE_PERCENT = 10L;

    private SettlementFeePolicy() {
    }

    public static Money calculateFee(Money grossAmount) {
        return grossAmount.percent(FEE_RATE_PERCENT);
    }
}
