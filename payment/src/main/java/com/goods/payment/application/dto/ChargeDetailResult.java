package com.goods.payment.application.dto;

import com.goods.payment.domain.entity.Charge;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.enumtype.ChargeStatus;
import java.time.LocalDateTime;
import java.util.UUID;

public record ChargeDetailResult(
        UUID chargeId,
        UUID memberId,
        UUID walletId,
        long requestedAmount,
        Long approvedAmount,
        String tossBankCode,
        String pgOrderId,
        String pgPaymentKey,
        ChargeStatus chargeStatus,
        LocalDateTime requestedAt,
        LocalDateTime approvedAt,
        LocalDateTime failedAt,
        String failureReason
) {

    public ChargeDetailResult(Charge charge) {
        this(charge.getId(),
             charge.getMemberId(),
             charge.getWalletId(),
             charge.getRequestedAmount().amount(),
             charge.findApprovedAmount().map(Money::amount).orElse(null),
             charge.getTossBankCode(),
             charge.getPgOrderId(),
             charge.getPgPaymentKey(),
             charge.getChargeStatus(),
             charge.getRequestedAt(),
             charge.getApprovedAt(),
             charge.getFailedAt(),
             charge.getFailureReason());
    }
}
