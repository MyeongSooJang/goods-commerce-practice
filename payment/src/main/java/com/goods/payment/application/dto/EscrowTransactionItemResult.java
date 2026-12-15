package com.goods.payment.application.dto;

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
}
