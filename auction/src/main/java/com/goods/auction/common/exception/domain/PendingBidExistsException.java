package com.goods.auction.common.exception.domain;

import com.goods.auction.common.exception.CustomException;
import com.goods.auction.common.exception.ErrorCode;

public class PendingBidExistsException extends CustomException {

    public PendingBidExistsException() {
        super(ErrorCode.PENDING_BID_EXISTS);
    }
}
