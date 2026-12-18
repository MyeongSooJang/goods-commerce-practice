package com.goods.settlement.application.service;

import com.goods.settlement.application.dto.SettlementRequestCommand;
import com.goods.settlement.application.dto.SettlementRequestResult;
import com.goods.settlement.common.exception.CustomException;
import com.goods.settlement.common.exception.ErrorCode;
import com.goods.settlement.domain.entity.Settlement;
import com.goods.settlement.domain.entity.SettlementItem;
import com.goods.settlement.domain.model.SettlementItems;
import com.goods.settlement.domain.repository.SettlementItemRepository;
import com.goods.settlement.domain.repository.SettlementRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
public class SettlementRequestService {

    private final SettlementRepository settlementRepository;
    private final SettlementItemRepository settlementItemRepository;
    private final SettlementPayoutService settlementPayoutService;
    private final TransactionTemplate transactionTemplate;

    public SettlementRequestResult requestSettlement(SettlementRequestCommand command) {
        UUID settlementId = transactionTemplate.execute(status -> {
            List<SettlementItem> lockedItems = settlementItemRepository.findAllBySellerIdAndSettlementItemIdInForUpdate(
                    command.sellerId(),
                    command.settlementItemIds()
            );
            SettlementItems items = new SettlementItems(lockedItems);
            items.validateContainsAll(command.settlementItemIds());
            return createSettlement(command.sellerId(), items);
        });
        return payoutAndFindResult(settlementId);
    }

    public SettlementRequestResult requestAllSettlement(UUID sellerId) {
        Objects.requireNonNull(sellerId, "sellerId must not be null.");
        UUID settlementId = transactionTemplate.execute(status -> {
            SettlementItems items = new SettlementItems(
                    settlementItemRepository.findAllRequestableBySellerIdForUpdate(sellerId)
            );
            return createSettlement(sellerId, items);
        });
        return payoutAndFindResult(settlementId);
    }

    private UUID createSettlement(UUID sellerId, SettlementItems items) {
        LocalDateTime now = LocalDateTime.now();
        Settlement settlement = Settlement.create(UUID.randomUUID(), sellerId, items, now);
        items.assignTo(settlement.getSettlementId());
        settlementRepository.save(settlement);
        settlementItemRepository.saveAll(items.values());
        return settlement.getSettlementId();
    }

    private SettlementRequestResult payoutAndFindResult(UUID settlementId) {
        settlementPayoutService.payout(settlementId);
        Settlement settlement = settlementRepository.findBySettlementId(settlementId)
                .orElseThrow(() -> new CustomException(
                        ErrorCode.SETTLEMENT_NOT_FOUND,
                        "정산 정보를 찾을 수 없습니다. settlementId=" + settlementId
                ));
        return new SettlementRequestResult(
                settlement,
                settlementItemRepository.countBySettlementId(settlementId)
        );
    }
}
