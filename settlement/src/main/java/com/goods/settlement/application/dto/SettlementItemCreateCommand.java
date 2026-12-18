package com.goods.settlement.application.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record SettlementItemCreateCommand(
        UUID orderId,
        UUID escrowId,
        UUID sellerId,
        BigDecimal grossAmount,
        LocalDateTime releasedAt
) {

    public SettlementItemCreateCommand {
        if (orderId == null) {
            throw new IllegalArgumentException("orderId must not be null.");
        }
        if (escrowId == null) {
            throw new IllegalArgumentException("escrowId must not be null.");
        }
        if (sellerId == null) {
            throw new IllegalArgumentException("sellerId must not be null.");
        }
        if (grossAmount == null || grossAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("grossAmount must be positive.");
        }
        if (releasedAt == null) {
            throw new IllegalArgumentException("releasedAt must not be null.");
        }
    }
}
