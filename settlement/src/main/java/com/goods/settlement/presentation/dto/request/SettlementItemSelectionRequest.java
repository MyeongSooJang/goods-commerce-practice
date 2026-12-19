package com.goods.settlement.presentation.dto.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

public record SettlementItemSelectionRequest(
        @NotEmpty(message = "settlementItemIds must not be empty.")
        List<@NotNull(message = "settlementItemId must not be null.") UUID> settlementItemIds
) {
}
