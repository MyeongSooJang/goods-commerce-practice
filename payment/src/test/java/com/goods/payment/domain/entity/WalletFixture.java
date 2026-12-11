package com.goods.payment.domain.entity;

import com.goods.payment.domain.model.Money;
import java.time.LocalDateTime;
import java.util.UUID;

public final class WalletFixture {

    private WalletFixture() {
    }

    public static Wallet withBalance(UUID walletId, UUID memberId, long balance, LocalDateTime at) {
        Wallet wallet = Wallet.create(walletId, memberId, at);
        if (balance > 0) {
            wallet.charge(UUID.randomUUID(), new Money(balance), UUID.randomUUID(), at);
        }
        return wallet;
    }
}
