package com.goods.payment.presentation.dto.response;

import com.goods.payment.application.dto.WalletResult;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * wallet 요약 조회 응답 DTO다.
 */
public record WalletSummaryResponse(
        UUID walletId,
        UUID memberId,
        long balance,
        LocalDateTime updatedAt
) {

    /**
     * application 결과를 presentation 응답으로 변환한다.
     */
    public static WalletSummaryResponse from(WalletResult result) {
        return new WalletSummaryResponse(
                result.walletId(),
                result.memberId(),
                result.balance(),
                result.updatedAt()
        );
    }
}
