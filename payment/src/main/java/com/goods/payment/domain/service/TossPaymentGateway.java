package com.goods.payment.domain.service;

import com.goods.payment.domain.model.TossPayment;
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
}
