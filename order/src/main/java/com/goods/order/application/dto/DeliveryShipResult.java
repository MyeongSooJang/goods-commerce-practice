package com.goods.order.application.dto;

import com.goods.order.domain.entity.Delivery;
import com.goods.order.domain.enumtype.DeliveryStatus;

public record DeliveryShipResult(
        String courier,
        String courierCode,
        String invoiceNumber,
        DeliveryStatus status
) {
    public static DeliveryShipResult from(Delivery delivery, String courierName) {
        return new DeliveryShipResult(
                courierName,
                delivery.getCourierCode(),
                delivery.getInvoiceNumber(),
                delivery.getStatus()
        );
    }
}
