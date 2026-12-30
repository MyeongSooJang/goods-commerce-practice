package com.goods.payment.application.dto;

import com.goods.payment.domain.entity.Charge;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.enumtype.ChargeStatus;
import java.time.LocalDateTime;
import java.util.UUID;

public record ChargeListItemResult(
        UUID chargeId,
        long requestedAmount,
        Long approvedAmount,
        ChargeStatus chargeStatus,
        String tossBankCode,
        LocalDateTime requestedAt,
        LocalDateTime approvedAt,
        LocalDateTime failedAt
) {

    public ChargeListItemResult(Charge charge) {
        this(charge.getId(),
             charge.getRequestedAmount().amount(),
             charge.findApprovedAmount().map(Money::amount).orElse(null),
             charge.getChargeStatus(),
             charge.getTossBankCode(),
             charge.getRequestedAt(),
             charge.getApprovedAt(),
             charge.getFailedAt());
    }
}
