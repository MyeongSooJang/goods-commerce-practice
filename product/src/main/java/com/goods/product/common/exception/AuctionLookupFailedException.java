package com.goods.product.common.exception;

public class AuctionLookupFailedException extends CustomException {
    public AuctionLookupFailedException() {
        super(ErrorCode.AUCTION_LOOKUP_FAILED);
    }
}
