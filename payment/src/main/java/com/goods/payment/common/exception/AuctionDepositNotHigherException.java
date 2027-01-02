package com.goods.payment.common.exception;

public class AuctionDepositNotHigherException extends CustomException {

    public AuctionDepositNotHigherException() {
        super(ErrorCode.AUCTION_DEPOSIT_NOT_HIGHER);
    }
}
