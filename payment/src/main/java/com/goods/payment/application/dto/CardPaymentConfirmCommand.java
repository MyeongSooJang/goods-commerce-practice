package com.goods.payment.application.dto;

import java.util.UUID;

public record CardPaymentConfirmCommand(
        UUID buyerId,
        UUID orderId,
        String paymentKey,
        long amount
) {
}
