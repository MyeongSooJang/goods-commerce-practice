package com.goods.settlement.domain.entity;

import com.goods.settlement.domain.model.SettlementItems;
import com.goods.settlement.domain.model.Money;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public final class SettlementFixture {

    public static final LocalDateTime NOW = LocalDateTime.of(2026, 3, 15, 12, 0, 0);

    private SettlementFixture() {
    }

    public static SettlementItem settlementItem(UUID sellerId, long grossAmount) {
        return SettlementItem.create(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                sellerId,
                new Money(grossAmount),
                NOW.minusDays(1),
                NOW.minusDays(1)
        );
    }

    public static Settlement processingSettlement(UUID sellerId, long grossAmount) {
        return processingSettlement(sellerId, grossAmount, NOW);
    }

    public static Settlement processingSettlement(UUID sellerId, long grossAmount, LocalDateTime requestedAt) {
        SettlementItem item = settlementItem(sellerId, grossAmount);
        return Settlement.create(UUID.randomUUID(), sellerId, new SettlementItems(List.of(item)), requestedAt);
    }
}
