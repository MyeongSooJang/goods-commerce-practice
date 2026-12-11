package com.goods.payment.domain.enumtype;

public enum WithdrawStatus {
    REQUESTED,
    PROCESSING,
    COMPLETED,
    FAILED;

    public boolean isInProgress() {
        return this == REQUESTED || this == PROCESSING;
    }
}
