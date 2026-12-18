package com.goods.payment.infrastructure.repository;

import com.goods.payment.domain.enumtype.WalletTransactionReferenceType;
import com.goods.payment.domain.entity.WalletTransaction;
import com.goods.payment.domain.repository.WalletTransactionRepository;
import java.util.Collection;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
public class WalletTransactionRepositoryImpl implements WalletTransactionRepository {

    private final WalletTransactionJpaRepository walletTransactionJpaRepository;

    public WalletTransactionRepositoryImpl(WalletTransactionJpaRepository walletTransactionJpaRepository) {
        this.walletTransactionJpaRepository = walletTransactionJpaRepository;
    }

    @Override
    public WalletTransaction save(WalletTransaction walletTransaction) {
        return walletTransactionJpaRepository.save(walletTransaction);
    }

    @Override
    public boolean existsByReferenceIdAndReferenceTypeIn(UUID referenceId, Collection<WalletTransactionReferenceType> referenceTypes) {
        return walletTransactionJpaRepository.existsByReferenceIdAndReferenceTypeIn(referenceId, referenceTypes);
    }

    @Override
    public Page<WalletTransaction> findByWalletId(UUID walletId, Pageable pageable) {
        return walletTransactionJpaRepository.findByWalletId(walletId, pageable);
    }
}
