package com.goods.payment.application.dto;

import com.goods.payment.domain.entity.OrderPayment;
import com.goods.payment.domain.enumtype.OrderPaymentMethod;
import com.goods.payment.domain.enumtype.OrderPaymentStatus;

import java.time.LocalDateTime;
import java.util.UUID;

public record OrderPaymentDetailResult(
        UUID orderPaymentId,
        UUID orderId,
        long totalAmount,
        OrderPaymentMethod paymentMethod,
        OrderPaymentStatus paymentStatus,
        LocalDateTime paidAt
) {

    public OrderPaymentDetailResult(OrderPayment orderPayment) {
        this(orderPayment.getId(),
             orderPayment.getOrderId(),
             orderPayment.getTotalAmount().amount(),
             orderPayment.getPaymentMethod(),
             orderPayment.getPaymentStatus(),
             orderPayment.getPaidAt());
    }
}
