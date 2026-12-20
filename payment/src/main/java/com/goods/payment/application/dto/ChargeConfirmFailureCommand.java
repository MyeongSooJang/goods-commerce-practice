package com.goods.payment.application.dto;

import com.goods.payment.common.exception.InvalidChargeRequestException;

public record ChargeConfirmFailureCommand(
        String orderId,
        String failureCode,
        String failureMessage
) {

    public ChargeConfirmFailureCommand {
        if (orderId == null || orderId.isBlank()) {
            throw new InvalidChargeRequestException("주문 ID는 필수입니다.");
        }
        if (failureMessage == null || failureMessage.isBlank()) {
            throw new InvalidChargeRequestException("실패 메시지는 필수입니다.");
        }
    }
}
