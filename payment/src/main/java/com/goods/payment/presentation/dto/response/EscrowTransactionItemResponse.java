package com.goods.payment.presentation.dto.response;

import com.goods.payment.application.dto.EscrowTransactionItemResult;
import com.goods.payment.domain.enumtype.EscrowEventType;
import java.time.LocalDateTime;
import java.util.UUID;

public record EscrowTransactionItemResponse(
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
    public static EscrowTransactionItemResponse from(EscrowTransactionItemResult result) {
        return new EscrowTransactionItemResponse(
                result.escrowTransactionId(),
                result.escrowId(),
                result.orderId(),
                result.orderItemId(),
                result.sellerMemberId(),
                result.transactionType(),
                result.amount(),
                result.beforeAmount(),
                result.afterAmount(),
                result.description(),
                result.occurredAt()
        );
    }
}
