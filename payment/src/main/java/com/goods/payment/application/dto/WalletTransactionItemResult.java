package com.goods.payment.application.dto;

import com.goods.payment.domain.entity.WalletTransaction;
import com.goods.payment.domain.enumtype.WalletTransactionType;
import com.goods.payment.domain.enumtype.WalletTransactionReferenceType;
import java.time.LocalDateTime;
import java.util.UUID;

public record WalletTransactionItemResult(
        UUID transactionId,
        WalletTransactionType transactionType,
        long amount,
        long balanceAfter,
        WalletTransactionReferenceType referenceType,
        UUID referenceId,
        String description,
        LocalDateTime createdAt
) {

    public WalletTransactionItemResult(WalletTransaction walletTransaction) {
        this(walletTransaction.getId(),
             walletTransaction.getTransactionType(),
             walletTransaction.getAmount(),
             walletTransaction.getBalanceAfter().amount(),
             walletTransaction.getReferenceType(),
             walletTransaction.getReferenceId(),
             walletTransaction.getDescription(),
             walletTransaction.getCreatedAt());
    }
}
