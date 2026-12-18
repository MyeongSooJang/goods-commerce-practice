package com.goods.settlement.presentation.dto.response;

import com.goods.settlement.domain.entity.SettlementItem;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record RequestableSettlementItemResponse(
        UUID settlementItemId,
        UUID escrowId,
        UUID orderId,
        BigDecimal grossAmount,
        BigDecimal feeAmount,
        BigDecimal netAmount,
        LocalDateTime releasedAt
) {

    public RequestableSettlementItemResponse(SettlementItem settlementItem) {
        this(
                settlementItem.getSettlementItemId(),
                settlementItem.getEscrowId(),
                settlementItem.getOrderId(),
                settlementItem.getGrossAmount(),
                settlementItem.getFeeAmount(),
                settlementItem.getNetAmount(),
                settlementItem.getReleasedAt()
        );
    }
}
