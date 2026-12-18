package com.goods.settlement.application.dto;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record SettlementRequestCommand(
        UUID sellerId,
        List<UUID> settlementItemIds
) {

    public SettlementRequestCommand {
        if (sellerId == null) {
            throw new IllegalArgumentException("sellerId must not be null.");
        }
        if (settlementItemIds == null || settlementItemIds.isEmpty()) {
            throw new IllegalArgumentException("settlementItemIds must not be empty.");
        }
        if (settlementItemIds.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("settlementItemId must not be null.");
        }
        settlementItemIds = List.copyOf(new LinkedHashSet<>(settlementItemIds));
    }
}
