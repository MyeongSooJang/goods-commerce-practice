package com.goods.payment.application.dto;

import com.goods.payment.common.exception.InvalidAuctionBidFeeRequestException;
import java.util.UUID;

public record AuctionDepositCommand(
        UUID bidId,
        UUID auctionId,
        UUID highestBidderId,
        long highestBidderFee
) {

    public AuctionDepositCommand {
        if (auctionId == null) {
            throw new InvalidAuctionBidFeeRequestException("경매 ID가 없어 예치금 처리를 진행할 수 없습니다.");
        }
        if (highestBidderId == null) {
            throw new InvalidAuctionBidFeeRequestException("최고 입찰자 ID가 없어 예치금 처리를 진행할 수 없습니다.");
        }
        if (highestBidderFee <= 0) {
            throw new InvalidAuctionBidFeeRequestException("최고 입찰자 예치금은 0보다 커야 합니다.");
        }
    }
}
