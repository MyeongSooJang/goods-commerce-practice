package com.goods.payment.common.exception;

public class PaymentGatewayRejectedException extends PaymentGatewayException {

    public PaymentGatewayRejectedException(String message, Throwable cause) {
        super(message, cause);
    }
}
