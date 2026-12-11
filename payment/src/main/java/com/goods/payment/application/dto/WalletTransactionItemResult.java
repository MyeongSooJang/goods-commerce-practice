package com.goods.payment.application.dto;

import com.goods.payment.domain.enumtype.WalletTransactionType;
import com.goods.payment.domain.enumtype.WalletTransactionReferenceType;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * wallet 거래 내역 목록의 단건 결과다.
 */
public record WalletTransactionItemResult(
        UUID transactionId,
        WalletTransactionType transactionType,
        BigDecimal amount,
        BigDecimal balanceAfter,
        WalletTransactionReferenceType referenceType,
        UUID referenceId,
        String description,
        LocalDateTime createdAt
) {
}
