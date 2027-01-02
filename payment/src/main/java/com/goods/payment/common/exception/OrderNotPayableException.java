package com.goods.payment.common.exception;

public class OrderNotPayableException extends InvalidCardPaymentRequestException {

    public OrderNotPayableException(String message, Throwable cause) {
        super(message, cause);
    }
}
