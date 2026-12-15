package com.goods.payment.application.dto;

public record RefundStepResult(
        PaymentRefundResult result,
        RefundNextAction nextAction
) {
}
