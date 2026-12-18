package com.goods.settlement.presentation.dto.response;

import com.goods.settlement.application.dto.SettlementRequestResult;
import com.goods.settlement.domain.enumtype.SettlementStatus;
import java.util.UUID;

public record SettlementRequestResponse(
        UUID settlementId,
        UUID sellerId,
        SettlementStatus settlementStatus,
        long settlementItemCount,
        long totalSalesAmount,
        long feeAmount,
        long finalSettlementAmount,
        String lastFailureReason
) {

    public SettlementRequestResponse(SettlementRequestResult result) {
        this(
                result.settlement().getSettlementId(),
                result.settlement().getSellerId(),
                result.settlement().getSettlementStatus(),
                result.settlementItemCount(),
                result.settlement().getTotalSalesAmount().amount(),
                result.settlement().getFeeAmount().amount(),
                result.settlement().getFinalSettlementAmount().amount(),
                result.settlement().getLastFailureReason()
        );
    }
}
