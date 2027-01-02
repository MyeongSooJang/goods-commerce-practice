package com.goods.product.common.exception;

public class NotAuctionProductException extends CustomException {
    public NotAuctionProductException() {
        super(ErrorCode.NOT_AUCTION_PRODUCT);
    }
}
