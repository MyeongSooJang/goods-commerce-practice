package com.goods.order.application.port.dto.response;

import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.PaymentStatus;
import com.goods.order.domain.model.Money;
import lombok.extern.slf4j.Slf4j;

import java.util.UUID;

@Slf4j
public record PaymentResult(
        UUID orderId,
        Long paidAmount,
        PaymentStatus status,
        String reasonCode
) {

    public void validatePaid(Order order) {
        if (!isPaid(order)) {
            log.warn("결제 결과가 주문과 맞지 않습니다. orderId={}, totalPrice={}, result={}",
                    order.getOrderId(), order.getTotalPrice().amount(), this);
            throw new CustomException(ErrorCode.PAYMENT_FAILED);
        }
    }

    private boolean isPaid(Order order) {
        return orderId.equals(order.getOrderId())
                && status == PaymentStatus.SUCCESS
                && order.hasTotalPrice(new Money(paidAmount));
    }
}
