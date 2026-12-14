package com.goods.payment.characterization;

import java.util.UUID;

/**
 * 특성 테스트에서 주문 결제 항목 하나(주문 항목, 판매자, 금액)를 나타낸다.
 */
record PaymentLineFixture(UUID orderItemId, UUID sellerId, long amount) {

    static PaymentLineFixture line(long amount) {
        return new PaymentLineFixture(UUID.randomUUID(), UUID.randomUUID(), amount);
    }

    static PaymentLineFixture line(UUID sellerId, long amount) {
        return new PaymentLineFixture(UUID.randomUUID(), sellerId, amount);
    }
}
