package com.goods.settlement.presentation.dto.response;

import com.goods.settlement.application.dto.SellerSettlementDetailResult;
import com.goods.settlement.domain.enumtype.SettlementStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record SellerSettlementDetailResponse(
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
        List<SellerSettlementDetailItemResponse> items
) {

    public static SellerSettlementDetailResponse from(SellerSettlementDetailResult result) {
        return new SellerSettlementDetailResponse(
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
                result.updatedAt(),
                result.items().stream().map(SellerSettlementDetailItemResponse::from).toList()
        );
    }
}
