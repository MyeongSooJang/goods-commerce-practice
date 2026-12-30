package com.goods.payment.application.dto;

import com.goods.payment.common.exception.InvalidChargeRequestException;
import java.util.UUID;

public record ChargeCreateCommand(
        UUID memberId,
        long amount
) {

    public ChargeCreateCommand {
        if (memberId == null) {
            throw new InvalidChargeRequestException("회원 ID는 필수입니다.");
        }
        if (amount <= 0) {
            throw new InvalidChargeRequestException("금액은 0보다 커야 합니다.");
        }
    }
}
