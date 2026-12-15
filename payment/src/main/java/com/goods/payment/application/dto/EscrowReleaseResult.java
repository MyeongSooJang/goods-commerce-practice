package com.goods.payment.application.dto;

import com.goods.payment.domain.enumtype.EscrowStatus;
import java.time.LocalDateTime;
import java.util.UUID;

public record EscrowReleaseResult(
        UUID orderId,
        long releasedAmount,
        EscrowStatus escrowStatus,
        LocalDateTime releasedAt
) {
}
