package com.goods.payment.application.dto;

import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WithdrawRequest;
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

    public WithdrawResult(WithdrawRequest withdrawRequest, Wallet wallet) {
        this(withdrawRequest.getId(),
             withdrawRequest.getAmount().amount(),
             withdrawRequest.getFee().amount(),
             withdrawRequest.getActualAmount().amount(),
             withdrawRequest.getMaskedBankAccount(),
             withdrawRequest.getStatus(),
             wallet.getBalance().amount(),
             withdrawRequest.getRequestedAt(),
             withdrawRequest.getProcessedAt());
    }
}
