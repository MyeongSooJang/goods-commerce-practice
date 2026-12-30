package com.goods.payment.infrastructure.client.dto.response;

import java.util.List;

public record OrderPaymentValidationResponse(
        Long totalAmount,
        List<OrderPaymentValidationOrderItemResponse> items
) {
}
