package com.goods.auction.common.exception.domain;

import com.goods.auction.common.exception.CustomException;
import com.goods.auction.common.exception.ErrorCode;

public class NotAuctionWinnerException extends CustomException {

    public NotAuctionWinnerException() {
        super(ErrorCode.NOT_AUCTION_WINNER);
    }
}
