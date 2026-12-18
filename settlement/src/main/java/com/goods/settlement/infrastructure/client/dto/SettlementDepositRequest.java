package com.goods.settlement.infrastructure.client.dto;

import java.util.UUID;

public record SettlementDepositRequest(
        UUID settlementId,
        UUID sellerMemberId,
        long payoutAmount
) {
}
