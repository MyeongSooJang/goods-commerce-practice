package com.goods.payment.application.service.fake;

import com.goods.payment.domain.enumtype.WalletTransactionReferenceType;
import com.goods.payment.domain.entity.WalletTransaction;
import com.goods.payment.domain.repository.WalletTransactionRepository;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public class InMemoryWalletTransactionRepository implements WalletTransactionRepository {

    private final List<WalletTransaction> saved = new ArrayList<>();

    @Override
    public WalletTransaction save(WalletTransaction walletTransaction) {
        saved.add(walletTransaction);
        return walletTransaction;
    }

    @Override
    public boolean existsByReferenceIdAndReferenceTypeIn(UUID referenceId, Collection<WalletTransactionReferenceType> referenceTypes) {
        return saved.stream().anyMatch(transaction -> referenceId.equals(transaction.getReferenceId())
                && referenceTypes.contains(transaction.getReferenceType()));
    }

    @Override
    public Page<WalletTransaction> findByWalletId(UUID walletId, Pageable pageable) {
        throw new UnsupportedOperationException();
    }

    public List<WalletTransaction> all() {
        return saved;
    }
}
