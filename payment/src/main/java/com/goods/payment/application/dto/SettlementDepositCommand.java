package com.goods.payment.application.dto;

import com.goods.payment.common.exception.InvalidSettlementPayoutRequestException;
import java.util.UUID;

public record SettlementDepositCommand(
        UUID settlementId,
        UUID sellerMemberId,
        long payoutAmount
) {

    public SettlementDepositCommand {
        if (settlementId == null) {
            throw new InvalidSettlementPayoutRequestException("정산 ID는 필수입니다.");
        }
        if (sellerMemberId == null) {
            throw new InvalidSettlementPayoutRequestException("판매자 회원 ID는 필수입니다.");
        }
        if (payoutAmount <= 0) {
            throw new InvalidSettlementPayoutRequestException("지급 금액은 0보다 커야 합니다.");
        }
    }
}
