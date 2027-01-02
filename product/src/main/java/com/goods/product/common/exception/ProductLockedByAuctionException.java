package com.goods.product.common.exception;

public class ProductLockedByAuctionException extends CustomException {
    public ProductLockedByAuctionException() {
        super(ErrorCode.PRODUCT_LOCKED_BY_AUCTION);
    }
}
