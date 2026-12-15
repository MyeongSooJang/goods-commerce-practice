package com.goods.payment.application.dto;

import com.goods.payment.domain.enumtype.WalletTransactionReferenceType;
import java.util.UUID;

public record SettlementPayoutCommand(
        UUID requestEventId,
        UUID settlementId,
        UUID sellerMemberId,
        long payoutAmount,
        WalletTransactionReferenceType settlementType
) {
}
