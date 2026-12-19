package com.goods.payment.domain.repository;

import com.goods.payment.common.exception.WalletNotFoundException;
import com.goods.payment.domain.entity.Wallet;
import java.util.Optional;
import java.util.UUID;

public interface WalletRepository {

    Optional<Wallet> findByWalletId(UUID walletId);

    Optional<Wallet> findByMemberId(UUID memberId);

    Optional<Wallet> findByMemberIdForUpdate(UUID memberId);

    Wallet save(Wallet wallet);

    void createIfAbsent(Wallet wallet);

    default Wallet findOrCreateByMemberId(Wallet newWallet) {
        createIfAbsent(newWallet);
        return findByMemberId(newWallet.getMemberId()).orElseThrow(WalletNotFoundException::new);
    }

    default Wallet findOrCreateByMemberIdForUpdate(Wallet newWallet) {
        createIfAbsent(newWallet);
        return findByMemberIdForUpdate(newWallet.getMemberId()).orElseThrow(WalletNotFoundException::new);
    }
}
