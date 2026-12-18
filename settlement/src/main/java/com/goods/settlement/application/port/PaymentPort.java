package com.goods.settlement.application.port;

import com.goods.settlement.domain.entity.Settlement;

public interface PaymentPort {

    void depositSettlement(Settlement settlement);
}
