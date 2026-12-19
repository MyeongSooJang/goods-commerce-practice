package com.goods.settlement.application.dto;

import com.goods.settlement.domain.entity.Settlement;

public record SettlementRequestResult(
        Settlement settlement,
        long settlementItemCount
) {
}
