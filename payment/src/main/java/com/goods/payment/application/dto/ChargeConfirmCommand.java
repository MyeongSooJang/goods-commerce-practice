package com.goods.payment.application.dto;

import com.goods.payment.domain.entity.Charge;
import com.goods.payment.common.exception.InvalidChargeRequestException;
import java.util.UUID;

public record ChargeConfirmCommand(
        UUID chargeId,
        String paymentKey,
        String pgOrderId,
        long amount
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
        if (amount <= 0) {
            throw new InvalidChargeRequestException("금액은 0보다 커야 합니다.");
        }
    }

    public static ChargeConfirmCommand restore(Charge charge) {
        return new ChargeConfirmCommand(charge.getId(),
                                        charge.getPgPaymentKey(),
                                        charge.getPgOrderId(),
                                        charge.getRequestedAmount().amount());
    }
}
