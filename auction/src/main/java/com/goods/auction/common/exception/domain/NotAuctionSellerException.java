package com.goods.auction.common.exception.domain;

import com.goods.auction.common.exception.CustomException;
import com.goods.auction.common.exception.ErrorCode;

public class NotAuctionSellerException extends CustomException {

    public NotAuctionSellerException() {
        super(ErrorCode.NOT_AUCTION_SELLER);
    }
}
