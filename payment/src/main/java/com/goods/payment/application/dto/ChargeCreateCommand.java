package com.goods.payment.application.dto;

import com.goods.payment.common.exception.InvalidChargeRequestException;
import java.math.BigDecimal;
import java.util.UUID;

public record ChargeCreateCommand(
        UUID memberId,
        BigDecimal amount
) {

    public ChargeCreateCommand {
        if (memberId == null) {
            throw new InvalidChargeRequestException("회원 ID는 필수입니다.");
        }
        if (amount == null) {
            throw new InvalidChargeRequestException("금액은 필수입니다.");
        }
    }
}
