package com.goods.payment.application.dto;

import com.goods.payment.domain.enumtype.ChargeStatus;
import java.time.LocalDateTime;
import java.util.UUID;

public record ChargeConfirmResult(
        UUID chargeId,
        ChargeStatus chargeStatus,
        long approvedAmount,
        long walletBalance,
        LocalDateTime approvedAt
) {
}
