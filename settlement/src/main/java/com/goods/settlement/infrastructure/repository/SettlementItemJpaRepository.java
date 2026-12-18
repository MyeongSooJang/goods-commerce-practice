package com.goods.settlement.infrastructure.repository;

import com.goods.settlement.domain.entity.SettlementItem;
import com.goods.settlement.domain.enumtype.SettlementItemStatus;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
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

    List<SettlementItem> findBySellerIdAndSettlementItemStatusAndGrossAmountGreaterThanOrderByReleasedAtDesc(
            UUID sellerId,
            SettlementItemStatus settlementItemStatus,
            BigDecimal grossAmount
    );

    boolean existsBySellerIdAndSettlementItemStatusAndGrossAmountGreaterThan(
            UUID sellerId,
            SettlementItemStatus settlementItemStatus,
            BigDecimal grossAmount
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select settlementItem
              from SettlementItem settlementItem
             where settlementItem.sellerId = :sellerId
               and settlementItem.settlementItemStatus = :settlementItemStatus
               and settlementItem.grossAmount > :minimumGrossAmount
             order by settlementItem.settlementItemId
            """)
    List<SettlementItem> findRequestableBySellerIdForUpdate(
            @Param("sellerId") UUID sellerId,
            @Param("settlementItemStatus") SettlementItemStatus settlementItemStatus,
            @Param("minimumGrossAmount") BigDecimal minimumGrossAmount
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
