package com.goods.settlement.application.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record SellerSettlementDetailItemResult(
        UUID settlementItemId,
        UUID orderId,
        UUID escrowId,
        long grossAmount,
        long feeAmount,
        long netAmount,
        LocalDateTime releasedAt
) {
}
