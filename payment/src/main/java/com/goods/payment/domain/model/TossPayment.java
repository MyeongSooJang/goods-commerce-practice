package com.goods.payment.domain.model;

import java.util.List;

public record TossPayment(
        String paymentKey,
        List<TossPaymentCancel> cancels
) {

    public TossPayment {
        cancels = cancels == null ? List.of() : List.copyOf(cancels);
    }

    public long findCanceledAmount() {
        return cancels.stream()
                .filter(TossPaymentCancel::isDone)
                .mapToLong(TossPaymentCancel::cancelAmount)
                .sum();
    }
}
