package com.goods.payment.infrastructure.client.dto.response;

import java.util.Set;

public record OrderApiErrorResponse(
        String code,
        String message
) {

    private static final String ORDER_NOT_AWAITING_PAYMENT = "ORDER_409_1";
    private static final String AUCTION_PAYMENT_OVERDUE = "ORDER_409_3";
    private static final Set<String> NOT_PAYABLE_CODES = Set.of(ORDER_NOT_AWAITING_PAYMENT, AUCTION_PAYMENT_OVERDUE);

    public boolean isNotPayable() {
        return code != null && NOT_PAYABLE_CODES.contains(code);
    }
}
