package com.goods.auction.common.exception.domain;

import com.goods.auction.common.exception.CustomException;
import com.goods.auction.common.exception.ErrorCode;

public class AuctionNotCancelableException extends CustomException {

    public AuctionNotCancelableException() {
        super(ErrorCode.AUCTION_NOT_CANCELABLE);
    }
}
