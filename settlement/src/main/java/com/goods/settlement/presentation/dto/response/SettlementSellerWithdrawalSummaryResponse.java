package com.goods.settlement.presentation.dto.response;

import com.goods.settlement.application.dto.SettlementWithdrawalSummaryResult;

public record SettlementSellerWithdrawalSummaryResponse(
        boolean hasPendingSettlement,
        boolean hasProcessingSettlement,
        boolean hasFailedSettlement,
        boolean hasPartialSettlementAvailable
) {

    public SettlementSellerWithdrawalSummaryResponse(SettlementWithdrawalSummaryResult result) {
        this(
                false,
                result.hasProcessingSettlement(),
                result.hasFailedSettlement(),
                result.hasRequestableItem()
        );
    }
}
