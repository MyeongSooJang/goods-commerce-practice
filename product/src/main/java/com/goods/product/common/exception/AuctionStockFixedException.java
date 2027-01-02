package com.goods.product.common.exception;

public class AuctionStockFixedException extends CustomException {
    public AuctionStockFixedException() {
        super(ErrorCode.AUCTION_STOCK_FIXED);
    }
}
