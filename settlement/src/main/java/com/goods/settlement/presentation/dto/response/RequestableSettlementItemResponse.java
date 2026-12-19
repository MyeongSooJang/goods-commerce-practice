package com.goods.settlement.presentation.dto.response;

import com.goods.settlement.domain.entity.SettlementItem;
import java.time.LocalDateTime;
import java.util.UUID;

public record RequestableSettlementItemResponse(
        UUID settlementItemId,
        UUID escrowId,
        UUID orderId,
        long grossAmount,
        long feeAmount,
        long netAmount,
        LocalDateTime releasedAt
) {

    public RequestableSettlementItemResponse(SettlementItem settlementItem) {
        this(
                settlementItem.getSettlementItemId(),
                settlementItem.getEscrowId(),
                settlementItem.getOrderId(),
                settlementItem.getGrossAmount().amount(),
                settlementItem.getFeeAmount().amount(),
                settlementItem.getNetAmount().amount(),
                settlementItem.getReleasedAt()
        );
    }
}
