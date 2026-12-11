package com.goods.payment.domain.repository;

import com.goods.payment.domain.enumtype.WalletTransactionReferenceType;
import com.goods.payment.domain.entity.WalletTransaction;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface WalletTransactionRepository {

    WalletTransaction save(WalletTransaction walletTransaction);

    Optional<WalletTransaction> findByReferenceIdAndReferenceType(UUID referenceId, WalletTransactionReferenceType referenceType);

    Page<WalletTransaction> findByWalletId(UUID walletId, Pageable pageable);
}
