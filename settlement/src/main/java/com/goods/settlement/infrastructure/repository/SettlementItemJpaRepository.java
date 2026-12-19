package com.goods.settlement.infrastructure.repository;

import com.goods.settlement.domain.entity.SettlementItem;
import com.goods.settlement.domain.enumtype.SettlementItemStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SettlementItemJpaRepository extends JpaRepository<SettlementItem, UUID> {

    boolean existsByEscrowId(UUID escrowId);

    long countBySettlementId(UUID settlementId);

    List<SettlementItem> findBySettlementIdOrderByReleasedAtDesc(UUID settlementId);

    List<SettlementItem> findBySellerIdAndSettlementItemStatusOrderByReleasedAtDesc(
            UUID sellerId,
            SettlementItemStatus settlementItemStatus
    );

    boolean existsBySellerIdAndSettlementItemStatus(UUID sellerId, SettlementItemStatus settlementItemStatus);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select settlementItem
              from SettlementItem settlementItem
             where settlementItem.sellerId = :sellerId
               and settlementItem.settlementItemStatus = :settlementItemStatus
             order by settlementItem.settlementItemId
            """)
    List<SettlementItem> findBySellerIdAndStatusForUpdate(
            @Param("sellerId") UUID sellerId,
            @Param("settlementItemStatus") SettlementItemStatus settlementItemStatus
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select settlementItem
              from SettlementItem settlementItem
             where settlementItem.sellerId = :sellerId
               and settlementItem.settlementItemId in :settlementItemIds
             order by settlementItem.settlementItemId
            """)
    List<SettlementItem> findBySellerIdAndSettlementItemIdInForUpdate(
            @Param("sellerId") UUID sellerId,
            @Param("settlementItemIds") List<UUID> settlementItemIds
    );
}
