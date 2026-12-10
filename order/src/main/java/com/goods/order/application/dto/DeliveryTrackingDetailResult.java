package com.goods.order.application.dto;

public record DeliveryTrackingDetailResult(
        String time,
        String location,
        String status
) {
}
