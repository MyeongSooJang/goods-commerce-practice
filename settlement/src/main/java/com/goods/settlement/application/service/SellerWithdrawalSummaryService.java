package com.goods.settlement.application.service;

import com.goods.settlement.application.dto.SettlementWithdrawalSummaryResult;
import com.goods.settlement.domain.enumtype.SettlementStatus;
import com.goods.settlement.domain.repository.SettlementItemRepository;
import com.goods.settlement.domain.repository.SettlementRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class SellerWithdrawalSummaryService {

    private final SettlementRepository settlementRepository;
    private final SettlementItemRepository settlementItemRepository;

    public SettlementWithdrawalSummaryResult summarize(UUID sellerId) {
        return new SettlementWithdrawalSummaryResult(
                settlementRepository.existsBySellerIdAndSettlementStatus(sellerId, SettlementStatus.PROCESSING),
                settlementRepository.existsBySellerIdAndSettlementStatus(sellerId, SettlementStatus.FAILED),
                settlementItemRepository.existsRequestableBySellerId(sellerId)
        );
    }
}
