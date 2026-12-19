package com.goods.settlement.presentation.dto.response;

import com.goods.settlement.application.dto.SellerSettlementListItemResult;
import com.goods.settlement.domain.enumtype.SettlementStatus;
import java.time.LocalDateTime;
import java.util.UUID;

public record SellerSettlementListItemResponse(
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

    public static SellerSettlementListItemResponse from(SellerSettlementListItemResult result) {
        return new SellerSettlementListItemResponse(
                result.settlementId(),
                result.sellerId(),
                result.settlementYear(),
                result.settlementMonth(),
                result.totalSalesAmount(),
                result.feeAmount(),
                result.finalSettlementAmount(),
                result.settledAmount(),
                result.settlementStatus(),
                result.settledAt(),
                result.lastFailureReason(),
                result.requestedAt(),
                result.updatedAt()
        );
    }
}
