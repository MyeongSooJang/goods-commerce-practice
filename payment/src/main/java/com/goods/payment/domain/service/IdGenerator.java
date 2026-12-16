package com.goods.payment.domain.service;

import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class IdGenerator {

    public UUID generateUuid() {
        return UUID.randomUUID();
    }

    public String generateChargePgOrderId(UUID chargeId) {
        return "CHARGE-" + chargeId;
    }
}
