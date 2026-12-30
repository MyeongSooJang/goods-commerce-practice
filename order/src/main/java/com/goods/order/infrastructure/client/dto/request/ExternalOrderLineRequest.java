package com.goods.order.infrastructure.client.dto.request;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

public record ExternalOrderLineRequest(
        UUID orderItemId,
        UUID sellerId,
        BigDecimal unitPriceSnapshot,
        int quantity,
        BigDecimal lineTotalPrice
) {

    public ExternalOrderLineRequest {
        unitPriceSnapshot = unitPriceSnapshot.setScale(0, RoundingMode.HALF_UP);
        lineTotalPrice = lineTotalPrice.setScale(0, RoundingMode.HALF_UP);
    }
}
