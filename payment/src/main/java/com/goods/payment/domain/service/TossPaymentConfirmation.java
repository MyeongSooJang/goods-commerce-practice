package com.goods.payment.domain.service;

import com.goods.payment.common.exception.ChargeConfirmationMismatchException;
import com.goods.payment.common.exception.InvalidCardPaymentRequestException;
import com.goods.payment.common.exception.PaymentGatewayException;
import com.goods.payment.domain.model.Money;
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
    private static final String TRANSFER_METHOD = "계좌이체";

    public void validateChargeConfirmation(String requestedPaymentKey, String requestedOrderId, Money requestedAmount) {
        if (!Objects.equals(paymentKey, requestedPaymentKey)) {
            throw new ChargeConfirmationMismatchException("Toss 승인 응답의 paymentKey가 충전 요청과 일치하지 않습니다.");
        }
        if (!Objects.equals(orderId, requestedOrderId)) {
            throw new ChargeConfirmationMismatchException("Toss 승인 응답의 orderId가 충전 요청과 일치하지 않습니다.");
        }
        if (!requestedAmount.equals(new Money(approvedAmount))) {
            throw new ChargeConfirmationMismatchException("Toss 승인 금액이 충전 요청 금액과 일치하지 않습니다.");
        }
    }

    public String resolveBankCode() {
        if (!TRANSFER_METHOD.equals(method)) {
            return null;
        }
        if (transferBankCode == null || transferBankCode.isBlank()) {
            throw new PaymentGatewayException("토스 계좌이체 응답에 bankCode가 없습니다.");
        }
        return transferBankCode;
    }

    public void validateCardPayment(String requestedOrderId, Money requestedAmount) {
        if (!Objects.equals(orderId, requestedOrderId)) {
            throw new InvalidCardPaymentRequestException("승인된 주문 ID가 요청 주문 ID와 일치하지 않습니다.");
        }
        if (!requestedAmount.equals(new Money(approvedAmount))) {
            throw new InvalidCardPaymentRequestException("승인된 결제 금액이 요청 금액과 일치하지 않습니다.");
        }
        if (!CARD_METHOD.equals(method) && !EASY_PAY_METHOD.equals(method)) {
            throw new InvalidCardPaymentRequestException("승인된 결제 수단이 카드가 아닙니다.");
        }
    }
}
