package com.goods.payment.presentation.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.UUID;

public record AuctionFeeVerificationRequest(
        @NotNull(message = "bidId는 필수입니다.")
        UUID bidId,

        @NotNull(message = "auctionId는 필수입니다.")
        UUID auctionId,

        UUID previousBidderId,

        @Positive(message = "previousBidderPaidFee는 0보다 커야 합니다.")
        Long previousBidderPaidFee,

        @NotNull(message = "highestBidderId는 필수입니다.")
        UUID highestBidderId,

        @NotNull(message = "highestBidderFee는 필수입니다.")
        @Positive(message = "highestBidderFee는 0보다 커야 합니다.")
        Long highestBidderFee
) {
}
