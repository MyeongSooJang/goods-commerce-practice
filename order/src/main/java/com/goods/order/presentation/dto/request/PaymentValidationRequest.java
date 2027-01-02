package com.goods.order.presentation.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.UUID;

public record PaymentValidationRequest(
        UUID buyerId,
        @NotNull
        @PositiveOrZero
        Long amount
) {
}
