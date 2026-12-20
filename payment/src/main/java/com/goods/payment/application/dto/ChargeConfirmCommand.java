package com.goods.payment.application.dto;

import com.goods.payment.common.exception.InvalidChargeRequestException;
import java.math.BigDecimal;
import java.util.UUID;

public record ChargeConfirmCommand(
        UUID chargeId,
        String paymentKey,
        String pgOrderId,
        BigDecimal amount
) {

    public ChargeConfirmCommand {
        if (chargeId == null) {
            throw new InvalidChargeRequestException("충전 ID는 필수입니다.");
        }
        if (paymentKey == null || paymentKey.isBlank()) {
            throw new InvalidChargeRequestException("paymentKey는 필수입니다.");
        }
        if (pgOrderId == null || pgOrderId.isBlank()) {
            throw new InvalidChargeRequestException("PG 주문 ID는 필수입니다.");
        }
        if (amount == null) {
            throw new InvalidChargeRequestException("금액은 필수입니다.");
        }
    }
}
