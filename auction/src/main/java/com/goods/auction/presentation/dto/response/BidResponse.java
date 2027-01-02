package com.goods.auction.presentation.dto.response;

import com.goods.auction.domain.entity.Bid;
import com.goods.auction.domain.enumtype.BidStatus;
import java.time.LocalDateTime;
import java.util.UUID;

public record BidResponse(
        UUID bidId,
        UUID auctionId,
        UUID bidderId,
        long bidPrice,
        long paymentAmount,
        BidStatus status,
        LocalDateTime createdAt
) {

    public static BidResponse from(Bid bid) {
        return new BidResponse(
                bid.getBidId(),
                bid.getAuction().getAuctionId(),
                bid.getBidderId(),
                bid.getBidPrice().amount(),
                bid.paymentAmount().amount(),
                bid.getStatus(),
                bid.getCreatedAt()
        );
    }
}
