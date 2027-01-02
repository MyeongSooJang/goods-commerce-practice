package com.goods.product.common.exception;

public class ProductHasScheduledAuctionException extends CustomException {
    public ProductHasScheduledAuctionException() {
        super(ErrorCode.PRODUCT_HAS_SCHEDULED_AUCTION);
    }
}
