package com.goods.payment.application.dto;

import com.goods.payment.domain.enumtype.WithdrawStatus;
import java.time.LocalDateTime;
import java.util.UUID;

public record WithdrawResult(
        UUID withdrawRequestId,
        long amount,
        long fee,
        long actualAmount,
        String maskedBankAccount,
        WithdrawStatus status,
        long walletBalance,
        LocalDateTime requestedAt,
        LocalDateTime processedAt
) {
}
