package com.goods.payment.application.dto;

import com.goods.payment.domain.model.CardPaymentGroup;
import java.util.UUID;

public record CardPaymentConfirmCommand(
        UUID buyerId,
        UUID orderId,
        String paymentKey,
        long amount
) {

    public static CardPaymentConfirmCommand restore(CardPaymentGroup group) {
        return new CardPaymentConfirmCommand(
                group.findBuyerId(),
                group.findOrderId(),
                group.findPaymentKey(),
                group.findRequestedAmount().amount());
    }
}
