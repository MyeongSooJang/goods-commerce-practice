package com.goods.payment.application.dto;

import java.util.UUID;

public record AuctionDepositCommand(
        UUID bidId,
        UUID auctionId,
        UUID highestBidderId,
        long highestBidderFee
) {
}
