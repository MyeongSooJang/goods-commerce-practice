package com.goods.payment.common.exception;

public class InvalidSettlementPayoutRequestException extends CustomException {

    public InvalidSettlementPayoutRequestException(String message) {
        super(ErrorCode.INVALID_SETTLEMENT_PAYOUT_REQUEST, message);
    }
}
