package com.goods.payment.domain.service;

import com.goods.payment.domain.model.TossPayment;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 외부 결제 게이트웨이 승인/취소를 추상화한 도메인 서비스 포트다.
 */
public interface TossPaymentGateway {

    TossPaymentConfirmation confirm(String paymentKey, String orderId, long amount);

    TossPaymentCancellation cancel(
            String paymentKey,
            String cancelReason,
            long cancelAmount,
            UUID refundId
    );

    TossPayment findPayment(String paymentKey);

    /**
     * 승인 API 응답에서 application이 사용하는 최소 필드만 담는 결과 타입이다.
     */
    record TossPaymentConfirmation(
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

    /**
     * 취소 API 응답에서 application이 사용하는 최소 필드만 담는 결과 타입이다.
     */
    record TossPaymentCancellation(
            String paymentKey,
            long canceledAmount,
            LocalDateTime canceledAt,
            String rawResponse
    ) {
    }
}
