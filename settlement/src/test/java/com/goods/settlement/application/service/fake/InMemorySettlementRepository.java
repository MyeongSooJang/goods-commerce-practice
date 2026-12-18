package com.goods.settlement.application.service.fake;

import com.goods.settlement.domain.entity.Settlement;
import com.goods.settlement.domain.enumtype.SettlementStatus;
import com.goods.settlement.domain.repository.SettlementRepository;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public class InMemorySettlementRepository implements SettlementRepository {

    private final Map<UUID, Settlement> byId = new LinkedHashMap<>();

    @Override
    public Settlement save(Settlement settlement) {
        byId.put(settlement.getSettlementId(), settlement);
        return settlement;
    }

    @Override
    public Optional<Settlement> findBySettlementId(UUID settlementId) {
        return Optional.ofNullable(byId.get(settlementId));
    }

    @Override
    public Optional<Settlement> findBySettlementIdAndSellerId(UUID settlementId, UUID sellerId) {
        return findBySettlementId(settlementId).filter(settlement -> settlement.getSellerId().equals(sellerId));
    }

    @Override
    public List<Settlement> findAllBySettlementStatus(SettlementStatus settlementStatus) {
        return byId.values().stream()
                .filter(settlement -> settlement.getSettlementStatus() == settlementStatus)
                .toList();
    }

    @Override
    public List<Settlement> findAllBySettlementStatusAndUpdatedAtBefore(
            SettlementStatus settlementStatus,
            LocalDateTime updatedAtBefore
    ) {
        return findAllBySettlementStatus(settlementStatus).stream()
                .filter(settlement -> settlement.getUpdatedAt().isBefore(updatedAtBefore))
                .toList();
    }

    @Override
    public boolean existsBySellerIdAndSettlementStatus(UUID sellerId, SettlementStatus settlementStatus) {
        return byId.values().stream().anyMatch(settlement ->
                settlement.getSellerId().equals(sellerId) && settlement.getSettlementStatus() == settlementStatus);
    }

    @Override
    public Page<Settlement> findBySellerIdWithFilters(
            UUID sellerId,
            SettlementStatus settlementStatus,
            Integer settlementYear,
            Integer settlementMonth,
            Pageable pageable
    ) {
        throw new UnsupportedOperationException();
    }
}
