package com.goods.payment.domain.service;

import com.goods.payment.common.exception.InvalidCardPaymentRequestException;
import com.goods.payment.domain.model.Money;
import java.util.List;

public record OrderPaymentValidationData(
        List<OrderPaymentValidationItemData> orderItems
) {

    public void validatePayableAmount(long requestedAmount) {
        if (orderItems == null || orderItems.isEmpty()) {
            throw new InvalidCardPaymentRequestException("주문 결제 검증 결과에 주문 항목이 없습니다.");
        }
        Money total = Money.ZERO;
        for (OrderPaymentValidationItemData orderItem : orderItems) {
            if (orderItem == null) {
                throw new InvalidCardPaymentRequestException("주문 결제 검증 결과에 비어 있는 주문 항목이 포함되어 있습니다.");
            }
            total = total.plus(orderItem.validateAndFindLineAmount());
        }
        if (!total.equals(new Money(requestedAmount))) {
            throw new InvalidCardPaymentRequestException("주문 항목 합계와 요청 결제 금액이 일치하지 않습니다.");
        }
    }
}
