package com.goods.auction.application.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDateTime;
import java.util.UUID;

/** 경매 등록 입력. Controller가 요청 본문으로 그대로 받는다. */
public record AuctionCreateCommand(
        @NotNull
        UUID productId,

        @NotBlank
        String productTitle,

        @NotBlank
        String thumbnailKey,

        @NotNull
        @Positive
        Long startPrice,

        @NotNull
        @Positive
        Long bidUnit,

        @NotNull
        LocalDateTime startedAt,

        @NotNull
        @Min(1)
        Integer durationMinutes
) {
}
