package com.goods.settlement.presentation.dto.response;

import com.goods.settlement.application.dto.SettlementRequestResult;
import com.goods.settlement.domain.enumtype.SettlementStatus;
import java.math.BigDecimal;
import java.util.UUID;

public record SettlementRequestResponse(
        UUID settlementId,
        UUID sellerId,
        SettlementStatus settlementStatus,
        long settlementItemCount,
        BigDecimal totalSalesAmount,
        BigDecimal feeAmount,
        BigDecimal finalSettlementAmount,
        String lastFailureReason
) {

    public SettlementRequestResponse(SettlementRequestResult result) {
        this(
                result.settlement().getSettlementId(),
                result.settlement().getSellerId(),
                result.settlement().getSettlementStatus(),
                result.settlementItemCount(),
                result.settlement().getTotalSalesAmount(),
                result.settlement().getFeeAmount(),
                result.settlement().getFinalSettlementAmount(),
                result.settlement().getLastFailureReason()
        );
    }
}
