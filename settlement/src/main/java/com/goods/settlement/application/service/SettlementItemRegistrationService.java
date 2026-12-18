package com.goods.settlement.application.service;

import com.goods.settlement.application.dto.SettlementItemCreateCommand;
import com.goods.settlement.domain.entity.SettlementItem;
import com.goods.settlement.domain.repository.SettlementItemRepository;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
@RequiredArgsConstructor
public class SettlementItemRegistrationService {

    private final SettlementItemRepository settlementItemRepository;

    public void registerSettlementItem(SettlementItemCreateCommand command) {
        if (settlementItemRepository.existsByEscrowId(command.escrowId())) {
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        settlementItemRepository.save(SettlementItem.create(
                UUID.randomUUID(),
                command.orderId(),
                command.escrowId(),
                command.sellerId(),
                command.grossAmount(),
                command.releasedAt(),
                now
        ));
    }
}
