package com.goods.payment.domain.model;

import com.goods.payment.common.exception.WithdrawAmountBelowMinimumException;

public class WithdrawPolicy {

    private static final Money MINIMUM_AMOUNT = new Money(5_000L);
    private static final Money FEE = new Money(1_000L);

    private WithdrawPolicy() {
    }

    public static void validateAmount(Money amount) {
        if (!amount.isEnough(MINIMUM_AMOUNT)) {
            throw new WithdrawAmountBelowMinimumException();
        }
    }

    public static Money calculateFee(Money amount) {
        return FEE;
    }
}
