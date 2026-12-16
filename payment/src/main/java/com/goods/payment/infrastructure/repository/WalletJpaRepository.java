package com.goods.payment.infrastructure.repository;

import com.goods.payment.domain.entity.Wallet;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WalletJpaRepository extends JpaRepository<Wallet, UUID> {

    Optional<Wallet> findByMemberId(UUID memberId);

    @Modifying
    @Query(value = """
            INSERT INTO payment.wallet (wallet_id, member_id, balance, updated_at, created_at)
            VALUES (:walletId, :memberId, :balance, :createdAt, :createdAt)
            ON CONFLICT (member_id) DO NOTHING
            """, nativeQuery = true)
    int createIfAbsent(UUID walletId, UUID memberId, long balance, LocalDateTime createdAt);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select wallet from Wallet wallet where wallet.memberId = :memberId")
    Optional<Wallet> findByMemberIdForUpdate(@Param("memberId") UUID memberId);
}
