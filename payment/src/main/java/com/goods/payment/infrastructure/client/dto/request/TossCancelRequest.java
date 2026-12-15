package com.goods.payment.infrastructure.client.dto.request;

public record TossCancelRequest(
        String cancelReason,
        Long cancelAmount
) {
}
