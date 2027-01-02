package com.goods.auction.common.exception.domain;

import com.goods.auction.common.exception.CustomException;
import com.goods.auction.common.exception.ErrorCode;

public class AuctionNotPendingPaymentException extends CustomException {

    public AuctionNotPendingPaymentException() {
        super(ErrorCode.AUCTION_NOT_PENDING_PAYMENT);
    }
}
