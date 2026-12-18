package com.goods.payment.domain.enumtype;

import java.util.List;

public enum WalletTransactionReferenceType {
    CHARGE,
    REFUND,
    ORDER,
    AUCTION_BID,
    WITHDRAW_REQUEST,
    SETTLEMENT,
    MONTHLY_SETTLEMENT,
    PARTIAL_SETTLEMENT;

    public static List<WalletTransactionReferenceType> settlementTypes() {
        return List.of(SETTLEMENT, MONTHLY_SETTLEMENT, PARTIAL_SETTLEMENT);
    }
}
