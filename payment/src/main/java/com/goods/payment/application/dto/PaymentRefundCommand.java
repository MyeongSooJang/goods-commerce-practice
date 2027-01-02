package com.goods.payment.application.dto;

import com.goods.payment.common.exception.InvalidOrderPaymentRequestException;
import com.goods.payment.domain.enumtype.PaymentRefundMethod;
import com.goods.payment.domain.enumtype.AuctionDepositHandling;
import com.goods.payment.domain.enumtype.PaymentRefundType;
import com.goods.payment.domain.model.Money;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public record PaymentRefundCommand(
        UUID orderId,
        UUID buyerMemberId,
        UUID orderCancelRequestId,
        PaymentRefundType refundType,
        String reason,
        List<PaymentRefundItemCommand> items,
        UUID auctionId,
        AuctionDepositHandling auctionDepositHandling
) {

    public PaymentRefundCommand {
        AuctionDepositHandling.validatePair(auctionId, auctionDepositHandling);
    }

    public void validateNoDuplicateItems() {
        Set<UUID> seenOrderItemIds = new HashSet<>();
        for (PaymentRefundItemCommand item : items) {
            if (!seenOrderItemIds.add(item.orderItemId())) {
                throw new InvalidOrderPaymentRequestException("환불 항목의 주문 항목 ID는 중복될 수 없습니다.");
            }
        }
    }

    public Money calculateTotalRefundAmount() {
        return items.stream()
                .map(item -> new Money(item.refundAmount()))
                .reduce(Money.ZERO, Money::plus);
    }

    public boolean isZeroRefund() {
        return !calculateTotalRefundAmount().isPositive();
    }

    public void validateReasonFor(PaymentRefundMethod method) {
        if (isZeroRefund()) {
            return;
        }
        if (method.requiresReason() && (reason == null || reason.isBlank())) {
            throw new InvalidOrderPaymentRequestException("카드 환불 사유는 필수입니다.");
        }
    }
}
