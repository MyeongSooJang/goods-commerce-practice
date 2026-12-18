package com.goods.payment.application.dto;

import java.util.UUID;

public record SettlementPayoutCommand(
        UUID requestEventId,
        UUID settlementId,
        UUID sellerMemberId,
        long payoutAmount
) {
}
