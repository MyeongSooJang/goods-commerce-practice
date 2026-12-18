package com.goods.settlement.presentation.dto.response;

import com.goods.settlement.application.dto.SellerSettlementDetailItemResult;
import java.time.LocalDateTime;
import java.util.UUID;

public record SellerSettlementDetailItemResponse(
        UUID settlementItemId,
        UUID orderId,
        UUID escrowId,
        long grossAmount,
        long feeAmount,
        long netAmount,
        LocalDateTime releasedAt
) {

    public static SellerSettlementDetailItemResponse from(SellerSettlementDetailItemResult result) {
        return new SellerSettlementDetailItemResponse(
                result.settlementItemId(),
                result.orderId(),
                result.escrowId(),
                result.grossAmount(),
                result.feeAmount(),
                result.netAmount(),
                result.releasedAt()
        );
    }
}
