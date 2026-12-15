package com.goods.payment.common.exception;

public class CardPaymentInProgressException extends CustomException {

    public CardPaymentInProgressException(String message) {
        super(ErrorCode.CARD_PAYMENT_IN_PROGRESS, message);
    }
}
