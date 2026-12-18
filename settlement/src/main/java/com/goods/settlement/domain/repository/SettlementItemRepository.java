package com.goods.settlement.domain.repository;

import com.goods.settlement.domain.entity.SettlementItem;
import java.util.List;
import java.util.UUID;

public interface SettlementItemRepository {

    SettlementItem save(SettlementItem settlementItem);

    List<SettlementItem> saveAll(List<SettlementItem> settlementItems);

    boolean existsByEscrowId(UUID escrowId);

    long countBySettlementId(UUID settlementId);

    List<SettlementItem> findAllBySettlementIdOrderByReleasedAtDesc(UUID settlementId);

    List<SettlementItem> findAllRequestableBySellerId(UUID sellerId);

    boolean existsRequestableBySellerId(UUID sellerId);

    List<SettlementItem> findAllRequestableBySellerIdForUpdate(UUID sellerId);

    List<SettlementItem> findAllBySellerIdAndSettlementItemIdInForUpdate(UUID sellerId, List<UUID> settlementItemIds);
}
