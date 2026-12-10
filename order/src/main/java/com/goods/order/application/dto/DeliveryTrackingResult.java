package com.goods.order.application.dto;

import java.util.List;

public record DeliveryTrackingResult(
        String courierCode,
        String invoiceNumber,
        boolean delivered,
        List<DeliveryTrackingDetailResult> details
) {
}
