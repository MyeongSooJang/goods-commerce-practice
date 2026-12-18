package com.goods.settlement.infrastructure.repository;

import com.goods.settlement.domain.entity.SettlementItem;
import com.goods.settlement.domain.enumtype.SettlementItemStatus;
import com.goods.settlement.domain.repository.SettlementItemRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
public class SettlementItemRepositoryImpl implements SettlementItemRepository {

    private final SettlementItemJpaRepository settlementItemJpaRepository;

    public SettlementItemRepositoryImpl(SettlementItemJpaRepository settlementItemJpaRepository) {
        this.settlementItemJpaRepository = settlementItemJpaRepository;
    }

    @Override
    public SettlementItem save(SettlementItem settlementItem) {
        return settlementItemJpaRepository.save(settlementItem);
    }

    @Override
    public List<SettlementItem> saveAll(List<SettlementItem> settlementItems) {
        return settlementItemJpaRepository.saveAll(settlementItems);
    }

    @Override
    public boolean existsByEscrowId(UUID escrowId) {
        return settlementItemJpaRepository.existsByEscrowId(escrowId);
    }

    @Override
    public long countBySettlementId(UUID settlementId) {
        return settlementItemJpaRepository.countBySettlementId(settlementId);
    }

    @Override
    public List<SettlementItem> findAllBySettlementIdOrderByReleasedAtDesc(UUID settlementId) {
        return settlementItemJpaRepository.findBySettlementIdOrderByReleasedAtDesc(settlementId);
    }

    @Override
    public List<SettlementItem> findAllRequestableBySellerId(UUID sellerId) {
        return settlementItemJpaRepository.findBySellerIdAndSettlementItemStatusAndGrossAmountGreaterThanOrderByReleasedAtDesc(
                sellerId,
                SettlementItemStatus.UNASSIGNED,
                BigDecimal.ZERO
        );
    }

    @Override
    public boolean existsRequestableBySellerId(UUID sellerId) {
        return settlementItemJpaRepository.existsBySellerIdAndSettlementItemStatusAndGrossAmountGreaterThan(
                sellerId,
                SettlementItemStatus.UNASSIGNED,
                BigDecimal.ZERO
        );
    }

    @Override
    public List<SettlementItem> findAllRequestableBySellerIdForUpdate(UUID sellerId) {
        return settlementItemJpaRepository.findRequestableBySellerIdForUpdate(
                sellerId,
                SettlementItemStatus.UNASSIGNED,
                BigDecimal.ZERO
        );
    }

    @Override
    public List<SettlementItem> findAllBySellerIdAndSettlementItemIdInForUpdate(
            UUID sellerId,
            List<UUID> settlementItemIds
    ) {
        return settlementItemJpaRepository.findBySellerIdAndSettlementItemIdInForUpdate(sellerId, settlementItemIds);
    }
}
