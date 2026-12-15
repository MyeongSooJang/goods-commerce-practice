package com.goods.payment.domain.model;

import java.time.LocalDateTime;

public record TossPaymentCancel(
        long cancelAmount,
        LocalDateTime canceledAt,
        String transactionKey,
        String cancelStatus
) {

    private static final String DONE = "DONE";

    public boolean isDone() {
        return DONE.equals(cancelStatus);
    }
}
