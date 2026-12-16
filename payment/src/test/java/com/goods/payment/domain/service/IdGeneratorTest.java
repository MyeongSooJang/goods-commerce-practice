package com.goods.payment.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class IdGeneratorTest {

    private final IdGenerator idGenerator = new IdGenerator();

    @Test
    void 충전_PG_주문번호는_CHARGE_접두사와_충전_ID로_만든다() {
        // given
        UUID chargeId = UUID.fromString("11111111-1111-1111-1111-111111111111");

        // when
        String pgOrderId = idGenerator.generateChargePgOrderId(chargeId);

        // then
        assertThat(pgOrderId).isEqualTo("CHARGE-11111111-1111-1111-1111-111111111111");
    }

    @Test
    void 서로_다른_충전_ID는_서로_다른_PG_주문번호가_된다() {
        // given
        UUID firstChargeId = UUID.randomUUID();
        UUID secondChargeId = UUID.randomUUID();

        // when
        String firstPgOrderId = idGenerator.generateChargePgOrderId(firstChargeId);
        String secondPgOrderId = idGenerator.generateChargePgOrderId(secondChargeId);

        // then
        assertThat(firstPgOrderId).isNotEqualTo(secondPgOrderId);
    }
}
