package com.goods.payment.application.dto;

import java.util.UUID;

public record AuctionDepositResult(
        UUID bidId,
        UUID auctionId,
        UUID highestBidderId,
        long heldAmount,
        UUID previousBidderId,
        long refundedAmount
) {
}
