package com.goods.payment.domain.service;

import com.goods.payment.common.exception.InvalidCardPaymentRequestException;
import com.goods.payment.domain.model.Money;
import java.math.BigDecimal;
import java.util.UUID;

public record OrderPaymentValidationItemData(
        UUID orderItemId,
        UUID sellerId,
        BigDecimal lineAmount
) {

    public Money validateAndFindLineAmount() {
        if (orderItemId == null) {
            throw new InvalidCardPaymentRequestException("주문 결제 검증 결과에 주문 항목 ID가 없습니다.");
        }
        if (sellerId == null) {
            throw new InvalidCardPaymentRequestException("주문 결제 검증 결과에 판매자 ID가 없습니다.");
        }
        if (lineAmount == null || lineAmount.signum() <= 0) {
            throw new InvalidCardPaymentRequestException("주문 결제 검증 결과의 주문 항목 금액이 올바르지 않습니다.");
        }
        return new Money(lineAmount.longValueExact());
    }
}
