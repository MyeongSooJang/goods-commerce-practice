package com.goods.settlement.application.dto;

import com.goods.settlement.domain.enumtype.SettlementStatus;
import java.time.LocalDateTime;
import java.util.UUID;

public record SellerSettlementListItemResult(
        UUID settlementId,
        UUID sellerId,
        Integer settlementYear,
        Integer settlementMonth,
        long totalSalesAmount,
        long feeAmount,
        long finalSettlementAmount,
        long settledAmount,
        SettlementStatus settlementStatus,
        LocalDateTime settledAt,
        String lastFailureReason,
        LocalDateTime requestedAt,
        LocalDateTime updatedAt
) {
}
