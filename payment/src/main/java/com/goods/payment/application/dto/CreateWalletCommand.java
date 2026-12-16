package com.goods.payment.application.dto;

import com.goods.payment.common.exception.InvalidChargeRequestException;
import java.time.LocalDateTime;
import java.util.UUID;

public record CreateWalletCommand(
        UUID memberId,
        LocalDateTime createdAt
) {

    public CreateWalletCommand {
        if (memberId == null) {
            throw new InvalidChargeRequestException("회원 ID는 필수입니다.");
        }
        if (createdAt == null) {
            throw new InvalidChargeRequestException("생성 시각은 필수입니다.");
        }
    }
}
