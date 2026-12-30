package com.goods.payment.application.dto;

import com.goods.payment.domain.enumtype.ChargeStatus;
import java.util.UUID;

public record ChargeCreateResult(
        UUID chargeId,
        UUID walletId,
        String pgOrderId,
        long amount,
        ChargeStatus chargeStatus
) {
}
