package com.goods.payment.infrastructure.client.dto.request;

public record TossConfirmRequest(
        String paymentKey,
        String orderId,
        Long amount
) {
}
