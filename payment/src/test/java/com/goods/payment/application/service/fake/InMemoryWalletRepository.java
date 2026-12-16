package com.goods.payment.application.service.fake;

import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.repository.WalletRepository;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class InMemoryWalletRepository implements WalletRepository {

    private final Map<UUID, Wallet> byMemberId = new HashMap<>();

    @Override
    public Optional<Wallet> findByWalletId(UUID walletId) {
        return byMemberId.values().stream().filter(wallet -> wallet.getId().equals(walletId)).findFirst();
    }

    @Override
    public Optional<Wallet> findByMemberId(UUID memberId) {
        return Optional.ofNullable(byMemberId.get(memberId));
    }

    @Override
    public Optional<Wallet> findByMemberIdForUpdate(UUID memberId) {
        return findByMemberId(memberId);
    }

    @Override
    public Wallet save(Wallet wallet) {
        byMemberId.put(wallet.getMemberId(), wallet);
        return wallet;
    }

    @Override
    public void createIfAbsent(Wallet wallet) {
        byMemberId.putIfAbsent(wallet.getMemberId(), wallet);
    }

    public Map<UUID, Wallet> all() {
        return byMemberId;
    }
}
