package com.goods.settlement.domain.model;

public record Money(long amount) {

    public static final Money ZERO = new Money(0L);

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
        return new Money(Math.multiplyExact(amount, ratePercent) / 100);
    }

    public boolean isPositive() {
        return amount > 0;
    }
}
