package com.goods.settlement.application.dto;

public record SettlementWithdrawalSummaryResult(
        boolean hasProcessingSettlement,
        boolean hasFailedSettlement,
        boolean hasRequestableItem
) {
}
