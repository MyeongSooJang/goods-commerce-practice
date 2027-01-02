package com.goods.auction.common.exception.domain;

import com.goods.auction.common.exception.CustomException;
import com.goods.auction.common.exception.ErrorCode;

public class ProductAlreadyInAuctionException extends CustomException {

    public ProductAlreadyInAuctionException() {
        super(ErrorCode.PRODUCT_ALREADY_IN_AUCTION);
    }
}
