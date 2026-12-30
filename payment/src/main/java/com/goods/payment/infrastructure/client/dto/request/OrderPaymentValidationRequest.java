package com.goods.payment.infrastructure.client.dto.request;

import java.util.UUID;

public record OrderPaymentValidationRequest(
        UUID buyerId,
        long amount
) {
}
