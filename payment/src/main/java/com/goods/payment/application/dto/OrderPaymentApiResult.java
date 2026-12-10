package com.goods.payment.application.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * 주문 결제 API 처리 결과다. Controller가 응답 본문으로 그대로 반환한다.
 * 기존 Kafka OrderPaymentResult 계약과 유사한 형태로 반환한다.
 */
public record OrderPaymentApiResult(
        UUID orderId,
        UUID buyerMemberId,
        BigDecimal amount,
        String status,
        String reasonCode
) {
}
