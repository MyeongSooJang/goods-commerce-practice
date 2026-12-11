package com.goods.payment.domain.enumtype;

public enum WalletTransactionType {
    CHARGE(BalanceDirection.INCREASE, "지갑 충전"),
    PURCHASE(BalanceDirection.DECREASE, "주문 결제"),
    AUCTION_DEPOSIT_HOLD(BalanceDirection.DECREASE, "경매 보증금 예치"),
    AUCTION_DEPOSIT_REFUND(BalanceDirection.INCREASE, "경매 보증금 환불"),
    WITHDRAWAL(BalanceDirection.DECREASE, "출금"),
    WITHDRAWAL_REFUND(BalanceDirection.INCREASE, "출금 실패 환불"),
    SETTLEMENT(BalanceDirection.INCREASE, "정산 지급"),
    REFUND(BalanceDirection.INCREASE, "주문 환불");

    private final BalanceDirection direction;
    private final String description;

    WalletTransactionType(BalanceDirection direction, String description) {
        this.direction = direction;
        this.description = description;
    }

    public boolean increasesBalance() {
        return direction == BalanceDirection.INCREASE;
    }

    public String description() {
        return description;
    }
}
