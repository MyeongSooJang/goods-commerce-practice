package com.goods.settlement.infrastructure.repository;

import com.goods.settlement.domain.entity.Settlement;
import com.goods.settlement.domain.enumtype.SettlementStatus;
import com.goods.settlement.domain.repository.SettlementRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
public class SettlementRepositoryImpl implements SettlementRepository {

    private final SettlementJpaRepository settlementJpaRepository;

    public SettlementRepositoryImpl(SettlementJpaRepository settlementJpaRepository) {
        this.settlementJpaRepository = settlementJpaRepository;
    }

    @Override
    public Settlement save(Settlement settlement) {
        return settlementJpaRepository.save(settlement);
    }

    @Override
    public Optional<Settlement> findBySettlementId(UUID settlementId) {
        return settlementJpaRepository.findBySettlementId(settlementId);
    }

    @Override
    public Optional<Settlement> findBySettlementIdAndSellerId(UUID settlementId, UUID sellerId) {
        return settlementJpaRepository.findBySettlementIdAndSellerId(settlementId, sellerId);
    }

    @Override
    public List<Settlement> findAllBySettlementStatus(SettlementStatus settlementStatus) {
        return settlementJpaRepository.findAllBySettlementStatus(settlementStatus);
    }

    @Override
    public List<Settlement> findAllBySettlementStatusAndUpdatedAtBefore(
            SettlementStatus settlementStatus,
            LocalDateTime updatedAtBefore
    ) {
        return settlementJpaRepository.findAllBySettlementStatusAndUpdatedAtBefore(settlementStatus, updatedAtBefore);
    }

    @Override
    public boolean existsBySellerIdAndSettlementStatus(UUID sellerId, SettlementStatus settlementStatus) {
        return settlementJpaRepository.existsBySellerIdAndSettlementStatus(sellerId, settlementStatus);
    }

    @Override
    public Page<Settlement> findBySellerIdWithFilters(
            UUID sellerId,
            SettlementStatus settlementStatus,
            Integer settlementYear,
            Integer settlementMonth,
            Pageable pageable
    ) {
        return settlementJpaRepository.findBySellerIdWithFilters(
                sellerId,
                settlementStatus,
                settlementYear,
                settlementMonth,
                pageable
        );
    }
}
