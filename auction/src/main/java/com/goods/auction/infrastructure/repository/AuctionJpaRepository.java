package com.goods.auction.infrastructure.repository;

import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.enumtype.AuctionStatus;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuctionJpaRepository extends JpaRepository<Auction, UUID> {

    @Query("""
            SELECT a FROM Auction a
            WHERE (:status IS NULL OR a.status = :status)
            """)
    Page<Auction> findAllByStatus(@Param("status") AuctionStatus status, Pageable pageable);

    boolean existsBySellerIdAndStatus(UUID sellerId, AuctionStatus status);

    @Query("""
            SELECT a
            FROM Auction a
            WHERE a.auctionId = :auctionId""")
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Auction> findWithLock(@Param("auctionId") UUID auctionId);

    @Query("""
            SELECT a
            FROM Auction a
            WHERE a.status = 'WAITING' AND a.startedAt <= :now
            """)
    List<Auction> findStartable(LocalDateTime now);

    @Query("""
            SELECT a.auctionId
            FROM Auction a
            WHERE a.status = 'ONGOING' AND a.endedAt <= :now
            """)
    List<UUID> findEndableIds(LocalDateTime now);

    @Query("""
            SELECT a.auctionId
            FROM Auction a
            WHERE a.status = 'PENDING_PAYMENT' AND a.paymentDueAt <= :latestDueAt
            """)
    List<UUID> findPaymentExpiredIds(@Param("latestDueAt") LocalDateTime latestDueAt);

    @Query("""
            SELECT a.auctionId
            FROM Auction a
            WHERE a.status = 'PENDING_PAYMENT'
              AND a.paymentRemindedAt IS NULL
              AND a.paymentDueAt > :now
              AND a.paymentDueAt <= :latestDueAt
            """)
    List<UUID> findPaymentReminderIds(@Param("now") LocalDateTime now,
                                      @Param("latestDueAt") LocalDateTime latestDueAt);

    @Query("""
            SELECT a
            FROM Auction a
            WHERE a.productId = :productId AND a.status IN ('WAITING', 'ONGOING')
            """)
    List<Auction> findActiveByProductId(@Param("productId") UUID productId);

    @Query("""
            SELECT COUNT(a) > 0
            FROM Auction a
            WHERE a.productId = :productId AND a.status IN ('WAITING', 'ONGOING', 'PENDING_PAYMENT')
            """)
    boolean existsInProgressByProductId(@Param("productId") UUID productId);

    List<Auction> findAllByProductId(UUID productId);

}
