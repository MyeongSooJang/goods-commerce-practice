package com.goods.payment.application.dto;

/**
 * 주문 결제 실패 사유다. 상수 이름이 그대로 응답과 결과 메시지의 reasonCode가 된다.
 */
public enum OrderPaymentFailureCode {
    DUPLICATE_ORDER_PAYMENT,
    WALLET_NOT_FOUND,
    INSUFFICIENT_BALANCE,
    INVALID_REQUEST,
    INTERNAL_ERROR
}
