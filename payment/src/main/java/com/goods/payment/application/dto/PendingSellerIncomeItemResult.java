package com.goods.payment.application.dto;

import com.goods.payment.domain.entity.Escrow;
import com.goods.payment.domain.enumtype.EscrowStatus;
import java.time.LocalDateTime;
import java.util.UUID;

public record PendingSellerIncomeItemResult(
        UUID escrowId,
        UUID orderId,
        long amount,
        EscrowStatus escrowStatus,
        LocalDateTime createdAt
) {

    public PendingSellerIncomeItemResult(Escrow escrow) {
        this(escrow.getId(),
             escrow.getOrderId(),
             escrow.getAmount().amount(),
             escrow.getEscrowStatus(),
             escrow.getCreatedAt());
    }
}
