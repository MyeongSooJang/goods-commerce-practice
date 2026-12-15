package com.goods.payment.domain.service;

import com.goods.payment.common.exception.InvalidCardPaymentRequestException;
import java.time.LocalDateTime;
import java.util.Objects;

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

    private static final String CARD_METHOD = "카드";
    private static final String EASY_PAY_METHOD = "간편결제";

    public void validateCardPayment(String requestedOrderId, long requestedAmount) {
        if (!Objects.equals(orderId, requestedOrderId)) {
            throw new InvalidCardPaymentRequestException("승인된 주문 ID가 요청 주문 ID와 일치하지 않습니다.");
        }
        if (approvedAmount != requestedAmount) {
            throw new InvalidCardPaymentRequestException("승인된 결제 금액이 요청 금액과 일치하지 않습니다.");
        }
        if (!CARD_METHOD.equals(method) && !EASY_PAY_METHOD.equals(method)) {
            throw new InvalidCardPaymentRequestException("승인된 결제 수단이 카드가 아닙니다.");
        }
    }
}
