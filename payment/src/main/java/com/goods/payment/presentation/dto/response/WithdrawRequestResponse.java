package com.goods.payment.presentation.dto.response;

import com.goods.payment.application.dto.WithdrawRequestResult;
import com.goods.payment.domain.enumtype.WithdrawStatus;
import java.time.LocalDateTime;
import java.util.UUID;

public record WithdrawRequestResponse(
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

    public static WithdrawRequestResponse from(WithdrawRequestResult result) {
        return new WithdrawRequestResponse(
                result.withdrawRequestId(),
                result.amount(),
                result.fee(),
                result.actualAmount(),
                result.maskedBankAccount(),
                result.status(),
                result.failureReason(),
                result.requestedAt(),
                result.processedAt()
        );
    }
}
