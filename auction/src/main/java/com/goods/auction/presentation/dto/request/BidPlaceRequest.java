package com.goods.auction.presentation.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record BidPlaceRequest(
        @NotNull
        @Positive
        Long bidPrice
) {
}
