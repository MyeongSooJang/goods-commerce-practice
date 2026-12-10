package com.goods.settlement.application.service;

import com.goods.settlement.application.dto.PartialSettlementCreateCommand;
import com.goods.settlement.application.dto.PartialSettlementCreateResult;
import com.goods.settlement.application.dto.PartialSettlementExecutionCommand;
import com.goods.settlement.application.dto.PartialSettlementExecutionResult;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 판매자 부분 정산 생성과 지급 요청 발행을 함께 처리하는 서비스다.
 */
@Service
@Transactional
public class PartialSettlementExecutionService {

    private final PartialSettlementCreationService partialSettlementCreationService;
    private final SettlementPayoutService settlementPayoutService;

    public PartialSettlementExecutionService(
            PartialSettlementCreationService partialSettlementCreationService,
            SettlementPayoutService settlementPayoutService
    ) {
        this.partialSettlementCreationService = partialSettlementCreationService;
        this.settlementPayoutService = settlementPayoutService;
    }

    public PartialSettlementExecutionResult executePartialSettlement(PartialSettlementExecutionCommand command) {
        Objects.requireNonNull(command, "command must not be null.");

        PartialSettlementCreateResult partialSettlementCreateResult = partialSettlementCreationService.createPartialSettlement(
                new PartialSettlementCreateCommand(
                        command.sellerId(),
                        command.settlementItemIds()
                )
        );
        settlementPayoutService.requestPayoutForPartialSettlement(partialSettlementCreateResult.settlementId());

        return new PartialSettlementExecutionResult(
                partialSettlementCreateResult.settlementId(),
                partialSettlementCreateResult.sellerId(),
                partialSettlementCreateResult.settlementType(),
                partialSettlementCreateResult.settlementStatus(),
                partialSettlementCreateResult.settlementItemCount(),
                partialSettlementCreateResult.totalSalesAmount(),
                partialSettlementCreateResult.feeAmount(),
                partialSettlementCreateResult.finalSettlementAmount()
        );
    }
}
