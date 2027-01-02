package com.goods.ai.domain.model;

public record Money(long amount) {

    private static final int PERCENT_BASE = 100;

    public Money {
        if (amount < 0) {
            throw new IllegalArgumentException("금액은 음수일 수 없습니다.");
        }
    }

    public Money raiseByPercent(int percent) {
        long raised = Math.multiplyExact(amount, (long) PERCENT_BASE + percent);
        return new Money(Math.addExact(raised, PERCENT_BASE / 2) / PERCENT_BASE);
    }

    public Money roundUpTo(Money unit) {
        long remainder = amount % unit.amount;
        if (remainder == 0) {
            return this;
        }
        return new Money(Math.addExact(amount - remainder, unit.amount));
    }

    public Money max(Money other) {
        return new Money(Math.max(amount, other.amount));
    }
}
