package com.goods.payment.application.dto;

import com.goods.payment.domain.entity.Wallet;
import java.time.LocalDateTime;
import java.util.UUID;

public record WalletResult(
        UUID walletId,
        UUID memberId,
        long balance,
        LocalDateTime updatedAt
) {

    public WalletResult(Wallet wallet) {
        this(wallet.getId(),
             wallet.getMemberId(),
             wallet.getBalance().amount(),
             wallet.getUpdatedAt());
    }
}
