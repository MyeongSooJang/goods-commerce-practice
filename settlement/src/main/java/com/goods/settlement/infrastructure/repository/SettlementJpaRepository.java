package com.goods.settlement.infrastructure.repository;

import com.goods.settlement.domain.entity.Settlement;
import com.goods.settlement.domain.enumtype.SettlementStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SettlementJpaRepository extends JpaRepository<Settlement, UUID> {

    Optional<Settlement> findBySettlementId(UUID settlementId);

    Optional<Settlement> findBySettlementIdAndSellerId(UUID settlementId, UUID sellerId);

    List<Settlement> findAllBySettlementStatus(SettlementStatus settlementStatus);

    List<Settlement> findAllBySettlementStatusAndUpdatedAtBefore(
            SettlementStatus settlementStatus,
            LocalDateTime updatedAtBefore
    );

    boolean existsBySellerIdAndSettlementStatus(UUID sellerId, SettlementStatus settlementStatus);

    @Query("""
            select settlement
              from Settlement settlement
             where settlement.sellerId = :sellerId
               and (:settlementStatus is null or settlement.settlementStatus = :settlementStatus)
               and (:settlementYear is null or settlement.settlementYear = :settlementYear)
               and (:settlementMonth is null or settlement.settlementMonth = :settlementMonth)
            """)
    Page<Settlement> findBySellerIdWithFilters(
            @Param("sellerId") UUID sellerId,
            @Param("settlementStatus") SettlementStatus settlementStatus,
            @Param("settlementYear") Integer settlementYear,
            @Param("settlementMonth") Integer settlementMonth,
            Pageable pageable
    );
}
