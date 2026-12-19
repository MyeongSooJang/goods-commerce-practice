package com.goods.payment.infrastructure.repository;

import com.goods.payment.domain.enumtype.WalletTransactionReferenceType;
import com.goods.payment.domain.entity.WalletTransaction;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WalletTransactionJpaRepository extends JpaRepository<WalletTransaction, UUID> {

    boolean existsByReferenceIdAndReferenceType(UUID referenceId, WalletTransactionReferenceType referenceType);

    Page<WalletTransaction> findByWalletId(UUID walletId, Pageable pageable);
}
