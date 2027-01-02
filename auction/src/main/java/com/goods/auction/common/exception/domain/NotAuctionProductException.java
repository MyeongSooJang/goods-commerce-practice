package com.goods.auction.common.exception.domain;

import com.goods.auction.common.exception.CustomException;
import com.goods.auction.common.exception.ErrorCode;

public class NotAuctionProductException extends CustomException {

    public NotAuctionProductException() {
        super(ErrorCode.NOT_AUCTION_PRODUCT);
    }
}
