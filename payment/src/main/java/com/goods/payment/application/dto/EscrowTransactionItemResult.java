package com.goods.payment.application.dto;

import com.goods.payment.domain.model.EscrowEvent;
import com.goods.payment.domain.enumtype.EscrowEventType;
import java.time.LocalDateTime;
import java.util.UUID;

public record EscrowTransactionItemResult(
        UUID escrowTransactionId,
        UUID escrowId,
        UUID orderId,
        UUID orderItemId,
        UUID sellerMemberId,
        EscrowEventType transactionType,
        long amount,
        long beforeAmount,
        long afterAmount,
        String description,
        LocalDateTime occurredAt
) {

    public EscrowTransactionItemResult(EscrowEvent escrowEvent) {
        this(escrowEvent.eventId(),
             escrowEvent.escrowId(),
             escrowEvent.orderId(),
             escrowEvent.orderItemId(),
             escrowEvent.sellerMemberId(),
             escrowEvent.eventType(),
             escrowEvent.changedAmount().amount(),
             escrowEvent.beforeAmount().amount(),
             escrowEvent.afterAmount().amount(),
             escrowEvent.description(),
             escrowEvent.occurredAt());
    }
}
