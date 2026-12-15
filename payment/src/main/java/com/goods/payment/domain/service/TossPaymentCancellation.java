package com.goods.payment.domain.service;

import java.time.LocalDateTime;

public record TossPaymentCancellation(
        String paymentKey,
        long canceledAmount,
        LocalDateTime canceledAt,
        String rawResponse
) {
}
