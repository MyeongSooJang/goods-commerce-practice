package com.goods.payment.presentation.dto.response;

import com.goods.payment.application.dto.WalletTransactionItemResult;
import com.goods.payment.domain.enumtype.WalletTransactionType;
import com.goods.payment.domain.enumtype.WalletTransactionReferenceType;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * wallet 거래 단건 응답 DTO다.
 */
public record WalletTransactionItemResponse(
        UUID transactionId,
        WalletTransactionType transactionType,
        BigDecimal amount,
        BigDecimal balanceAfter,
        WalletTransactionReferenceType referenceType,
        UUID referenceId,
        String description,
        LocalDateTime createdAt
) {

    /**
     * application 결과를 presentation 응답으로 변환한다.
     */
    public static WalletTransactionItemResponse from(WalletTransactionItemResult result) {
        return new WalletTransactionItemResponse(
                result.transactionId(),
                result.transactionType(),
                result.amount(),
                result.balanceAfter(),
                result.referenceType(),
                result.referenceId(),
                result.description(),
                result.createdAt()
        );
    }
}
