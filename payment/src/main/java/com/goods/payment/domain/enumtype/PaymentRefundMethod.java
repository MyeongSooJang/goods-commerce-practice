package com.goods.payment.domain.enumtype;

public enum PaymentRefundMethod {
    WALLET,
    CARD;

    public boolean requiresReason() {
        return this == CARD;
    }
}
