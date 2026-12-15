package com.goods.payment.domain.service;

import java.time.LocalDateTime;

public record TossPaymentConfirmation(
        String paymentKey,
        String orderId,
        long approvedAmount,
        LocalDateTime approvedAt,
        String method,
        String transferBankCode,
        String cardCompany,
        String rawResponse
) {
}
