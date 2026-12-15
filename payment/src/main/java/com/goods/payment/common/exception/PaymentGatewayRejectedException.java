package com.goods.payment.common.exception;

public class PaymentGatewayRejectedException extends PaymentGatewayException {

    public PaymentGatewayRejectedException(String message, Throwable cause) {
        super(message, cause);
    }

    public PaymentGatewayRejectedException(String message,
                                           int httpStatus,
                                           String responseBody,
                                           Throwable cause)
    {
        super(message, httpStatus, responseBody, cause);
    }
}
