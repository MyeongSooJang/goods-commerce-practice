package com.goods.settlement.domain.repository;

import com.goods.settlement.domain.entity.Settlement;
import com.goods.settlement.domain.enumtype.SettlementStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface SettlementRepository {

    Settlement save(Settlement settlement);

    Optional<Settlement> findBySettlementId(UUID settlementId);

    Optional<Settlement> findBySettlementIdAndSellerId(UUID settlementId, UUID sellerId);

    List<Settlement> findAllBySettlementStatus(SettlementStatus settlementStatus);

    List<Settlement> findAllBySettlementStatusAndUpdatedAtBefore(
            SettlementStatus settlementStatus,
            LocalDateTime updatedAtBefore
    );

    boolean existsBySellerIdAndSettlementStatus(UUID sellerId, SettlementStatus settlementStatus);

    Page<Settlement> findBySellerIdWithFilters(
            UUID sellerId,
            SettlementStatus settlementStatus,
            Integer settlementYear,
            Integer settlementMonth,
            Pageable pageable
    );
}
