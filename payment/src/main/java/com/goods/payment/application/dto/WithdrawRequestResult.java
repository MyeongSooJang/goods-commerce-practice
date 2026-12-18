package com.goods.payment.application.dto;

import com.goods.payment.domain.entity.WithdrawRequest;
import com.goods.payment.domain.enumtype.WithdrawStatus;
import java.time.LocalDateTime;
import java.util.UUID;

public record WithdrawRequestResult(
        UUID withdrawRequestId,
        long amount,
        long fee,
        long actualAmount,
        String maskedBankAccount,
        WithdrawStatus status,
        String failureReason,
        LocalDateTime requestedAt,
        LocalDateTime processedAt
) {

    public WithdrawRequestResult(WithdrawRequest withdrawRequest) {
        this(withdrawRequest.getId(),
             withdrawRequest.getAmount().amount(),
             withdrawRequest.getFee().amount(),
             withdrawRequest.getActualAmount().amount(),
             withdrawRequest.getMaskedBankAccount(),
             withdrawRequest.getStatus(),
             withdrawRequest.getFailureReason(),
             withdrawRequest.getRequestedAt(),
             withdrawRequest.getProcessedAt());
    }
}
