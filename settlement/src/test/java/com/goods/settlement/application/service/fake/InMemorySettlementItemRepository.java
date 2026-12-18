package com.goods.settlement.application.service.fake;

import com.goods.settlement.domain.entity.SettlementItem;
import com.goods.settlement.domain.enumtype.SettlementItemStatus;
import com.goods.settlement.domain.repository.SettlementItemRepository;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class InMemorySettlementItemRepository implements SettlementItemRepository {

    private final Map<UUID, SettlementItem> byId = new LinkedHashMap<>();

    @Override
    public SettlementItem save(SettlementItem settlementItem) {
        byId.put(settlementItem.getSettlementItemId(), settlementItem);
        return settlementItem;
    }

    @Override
    public List<SettlementItem> saveAll(List<SettlementItem> settlementItems) {
        settlementItems.forEach(this::save);
        return settlementItems;
    }

    @Override
    public boolean existsByEscrowId(UUID escrowId) {
        return byId.values().stream().anyMatch(item -> item.getEscrowId().equals(escrowId));
    }

    @Override
    public long countBySettlementId(UUID settlementId) {
        return byId.values().stream().filter(item -> settlementId.equals(item.getSettlementId())).count();
    }

    @Override
    public List<SettlementItem> findAllBySettlementIdOrderByReleasedAtDesc(UUID settlementId) {
        return byId.values().stream().filter(item -> settlementId.equals(item.getSettlementId())).toList();
    }

    @Override
    public List<SettlementItem> findAllRequestableBySellerId(UUID sellerId) {
        return byId.values().stream()
                .filter(item -> item.getSellerId().equals(sellerId))
                .filter(item -> item.getSettlementItemStatus() == SettlementItemStatus.UNASSIGNED)
                .filter(item -> item.getGrossAmount().compareTo(BigDecimal.ZERO) > 0)
                .toList();
    }

    @Override
    public boolean existsRequestableBySellerId(UUID sellerId) {
        return !findAllRequestableBySellerId(sellerId).isEmpty();
    }

    @Override
    public List<SettlementItem> findAllRequestableBySellerIdForUpdate(UUID sellerId) {
        return findAllRequestableBySellerId(sellerId);
    }

    @Override
    public List<SettlementItem> findAllBySellerIdAndSettlementItemIdInForUpdate(
            UUID sellerId,
            List<UUID> settlementItemIds
    ) {
        return byId.values().stream()
                .filter(item -> item.getSellerId().equals(sellerId))
                .filter(item -> settlementItemIds.contains(item.getSettlementItemId()))
                .toList();
    }
}
