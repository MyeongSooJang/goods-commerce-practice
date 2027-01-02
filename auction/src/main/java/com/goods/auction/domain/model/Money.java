package com.goods.auction.domain.model;

public record Money(long amount) {

    public Money {
        if (amount < 0) {
            throw new IllegalArgumentException("금액은 음수일 수 없습니다.");
        }
    }

    public Money plus(Money other) {
        return new Money(Math.addExact(amount, other.amount));
    }

    public Money minus(Money other) {
        return new Money(amount - other.amount);
    }

    public Money percent(long ratePercent) {
        return new Money(Math.addExact(Math.multiplyExact(amount, ratePercent), 50L) / 100L);
    }

    public boolean isPositive() {
        return amount > 0;
    }

    public boolean isGreaterThan(Money other) {
        return amount > other.amount;
    }

    public boolean isLessThan(Money other) {
        return amount < other.amount;
    }

    public boolean isMultipleOf(Money unit) {
        return amount % unit.amount == 0;
    }
}
