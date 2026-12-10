package com.goods.order.application.dto;

public record DeliveryStatusCountResult(
        long preparing,
        long shipped,
        long delivered
) {}
