package com.goods.payment.infrastructure.messaging.kafka.contract;

import com.goods.payment.domain.enumtype.ConfirmationType;
import java.time.Instant;
import java.util.UUID;

/**
 * 주문 구매확정 이벤트의 Kafka 계약 메시지다.
 */
public record OrderPurchaseConfirmedMessage(
        String eventId,
        UUID orderId,
        UUID sellerMemberId,
        Instant confirmedAt,
        ConfirmationType confirmationType, // 구매 확정 방식
        UUID auctionId,
        UUID buyerMemberId
) {
}
