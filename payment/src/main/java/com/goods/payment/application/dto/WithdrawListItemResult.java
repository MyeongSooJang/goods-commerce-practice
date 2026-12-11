package com.goods.payment.application.dto;

import com.goods.payment.domain.entity.WithdrawRequest;
import com.goods.payment.domain.enumtype.WithdrawStatus;
import java.time.LocalDateTime;
import java.util.UUID;

public record WithdrawListItemResult(
        UUID withdrawRequestId,
        long amount,
        long fee,
        long actualAmount,
        String maskedBankAccount,
        WithdrawStatus status,
        LocalDateTime requestedAt,
        LocalDateTime processedAt
) {

    public WithdrawListItemResult(WithdrawRequest withdrawRequest) {
        this(withdrawRequest.getWithdrawRequestId(),
             withdrawRequest.getAmount().amount(),
             withdrawRequest.getFee().amount(),
             withdrawRequest.getActualAmount().amount(),
             withdrawRequest.getMaskedBankAccount(),
             withdrawRequest.getStatus(),
             withdrawRequest.getRequestedAt(),
             withdrawRequest.getProcessedAt());
    }
}
