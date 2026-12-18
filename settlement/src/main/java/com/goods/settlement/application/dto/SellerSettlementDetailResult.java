package com.goods.settlement.application.dto;

import com.goods.settlement.domain.enumtype.SettlementStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record SellerSettlementDetailResult(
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
        LocalDateTime updatedAt,
        List<SellerSettlementDetailItemResult> items
) {
}
