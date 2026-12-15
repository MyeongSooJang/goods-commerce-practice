package com.goods.payment.common.exception;

public class RefundInProgressException extends InvalidOrderPaymentRequestException {

    public RefundInProgressException(String message) {
        super(message);
    }
}
