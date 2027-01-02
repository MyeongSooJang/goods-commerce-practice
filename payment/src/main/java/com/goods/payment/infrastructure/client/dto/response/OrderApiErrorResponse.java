package com.goods.payment.infrastructure.client.dto.response;

public record OrderApiErrorResponse(
        String code,
        String message
) {

    private static final String ORDER_NOT_AWAITING_PAYMENT = "ORDER_409_1";

    public boolean isNotPayable() {
        return ORDER_NOT_AWAITING_PAYMENT.equals(code);
    }
}
