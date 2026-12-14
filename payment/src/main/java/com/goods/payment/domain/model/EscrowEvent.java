package com.goods.payment.domain.model;

import com.goods.payment.domain.enumtype.EscrowEventType;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 에스크로 금액이 바뀐 사건 한 줄이다. 저장하지 않고 {@link EscrowEvents}가 에스크로와 환불 항목에서 만든다.
 */
public record EscrowEvent(
        UUID eventId,
        UUID escrowId,
        UUID orderId,
        UUID orderItemId,
        UUID sellerMemberId,
        EscrowEventType eventType,
        Money changedAmount,
        Money beforeAmount,
        Money afterAmount,
        String description,
        LocalDateTime occurredAt
) {
}
