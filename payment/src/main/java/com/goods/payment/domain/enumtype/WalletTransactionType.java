package com.goods.payment.domain.enumtype;

public enum WalletTransactionType {
    CHARGE(Direction.IN, "wallet charge"),
    PURCHASE(Direction.OUT, "order purchase"),
    AUCTION_DEPOSIT_HOLD(Direction.OUT, "auction deposit hold"),
    AUCTION_DEPOSIT_REFUND(Direction.IN, "auction deposit refund"),
    WITHDRAWAL(Direction.OUT, "wallet withdraw"),
    WITHDRAWAL_REFUND(Direction.IN, "wallet withdraw refund"),
    SETTLEMENT(Direction.IN, "정산 지급"),
    REFUND(Direction.IN, "order refund");

    private enum Direction { IN, OUT }

    private final Direction direction;
    private final String description;

    WalletTransactionType(Direction direction, String description) {
        this.direction = direction;
        this.description = description;
    }

    public boolean increasesBalance() {
        return direction == Direction.IN;
    }

    public String description() {
        return description;
    }
}
