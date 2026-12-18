package com.goods.settlement.application.service.fake;

import com.goods.settlement.application.port.PaymentPort;
import com.goods.settlement.common.exception.PayoutFailedException;
import com.goods.settlement.domain.entity.Settlement;
import com.goods.settlement.domain.enumtype.PayoutFailureReason;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class FakePaymentPort implements PaymentPort {

    private final List<UUID> depositedSettlementIds = new ArrayList<>();
    private PayoutFailureReason failureReason;

    public void failWith(PayoutFailureReason failureReason) {
        this.failureReason = failureReason;
    }

    public void succeed() {
        this.failureReason = null;
    }

    public List<UUID> depositedSettlementIds() {
        return depositedSettlementIds;
    }

    @Override
    public void depositSettlement(Settlement settlement) {
        depositedSettlementIds.add(settlement.getSettlementId());
        if (failureReason != null) {
            throw new PayoutFailedException(failureReason, new RuntimeException("payment 호출 실패"));
        }
    }
}
