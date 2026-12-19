package com.goods.settlement.application.service;

import com.goods.settlement.domain.entity.SettlementItem;
import com.goods.settlement.domain.repository.SettlementItemRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RequestableSettlementItemService {

    private final SettlementItemRepository settlementItemRepository;

    public List<SettlementItem> findRequestableItems(UUID sellerId) {
        return settlementItemRepository.findAllRequestableBySellerId(sellerId);
    }
}
