package com.goods.auction.infrastructure.messaging.kafka.message;

import java.math.BigDecimal;
import java.util.UUID;

/** payment에 보내는 입찰 보증금 처리 요청 payload. */
public record BidFeeChargeRequestedMessage(
        UUID bidId,
        UUID auctionId,
        UUID highestBidderId,
        BigDecimal highestBidderFee
) {
}
