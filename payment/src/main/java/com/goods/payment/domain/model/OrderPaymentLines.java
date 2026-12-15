package com.goods.payment.domain.model;

import com.goods.payment.common.exception.InvalidOrderPaymentRequestException;
import com.goods.payment.domain.service.OrderPaymentValidationItemData;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class OrderPaymentLines {

    private final List<OrderPaymentValidationItemData> lines;

    public OrderPaymentLines(List<OrderPaymentValidationItemData> lines) {
        this.lines = lines;
    }

    public void validatePayableAmount(BigDecimal orderAmount) {
        if (orderAmount == null || orderAmount.signum() <= 0) {
            throw new InvalidOrderPaymentRequestException("주문 금액은 0보다 커야 합니다.");
        }
        if (lines == null || lines.isEmpty()) {
            throw new InvalidOrderPaymentRequestException("결제 라인은 비어 있을 수 없습니다.");
        }

        Set<UUID> orderItemIds = new HashSet<>();
        BigDecimal totalLineAmount = BigDecimal.ZERO;
        for (OrderPaymentValidationItemData line : lines) {
            validateLine(line, orderItemIds);
            totalLineAmount = totalLineAmount.add(line.lineAmount());
        }

        if (totalLineAmount.compareTo(orderAmount) != 0) {
            throw new InvalidOrderPaymentRequestException("주문 항목 금액 합계와 주문 금액이 일치해야 합니다.");
        }
    }

    private void validateLine(OrderPaymentValidationItemData line, Set<UUID> orderItemIds) {
        if (line == null) {
            throw new InvalidOrderPaymentRequestException("결제 라인에 비어 있는 항목이 포함될 수 없습니다.");
        }
        if (line.orderItemId() == null) {
            throw new InvalidOrderPaymentRequestException("주문 항목 ID는 필수입니다.");
        }
        if (!orderItemIds.add(line.orderItemId())) {
            throw new InvalidOrderPaymentRequestException("주문 라인의 주문 항목 ID는 중복될 수 없습니다.");
        }
        if (line.sellerId() == null) {
            throw new InvalidOrderPaymentRequestException("판매자 회원 ID는 필수입니다.");
        }
        if (line.lineAmount() == null || line.lineAmount().signum() <= 0) {
            throw new InvalidOrderPaymentRequestException("주문 항목 금액은 0보다 커야 합니다.");
        }
    }
}
