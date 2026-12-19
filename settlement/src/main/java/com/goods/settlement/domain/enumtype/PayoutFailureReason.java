package com.goods.settlement.domain.enumtype;

import java.util.Arrays;
import java.util.Optional;

public enum PayoutFailureReason {

    WALLET_NOT_FOUND(false),
    INVALID_PAYOUT_AMOUNT(false),
    DUPLICATE_PAYOUT(false),
    SETTLEMENT_NOT_FOUND(true),
    TEMPORARY_DB_ERROR(true),
    KAFKA_PUBLISH_ERROR(true),
    INTERNAL_ERROR(true);

    private final boolean retryable;

    PayoutFailureReason(boolean retryable) {
        this.retryable = retryable;
    }

    public boolean isRetryable() {
        return retryable;
    }

    public static Optional<PayoutFailureReason> find(String name) {
        return Arrays.stream(values())
                .filter(reason -> reason.name().equals(name))
                .findFirst();
    }
}
