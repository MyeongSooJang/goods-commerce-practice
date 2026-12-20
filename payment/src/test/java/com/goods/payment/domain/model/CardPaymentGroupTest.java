package com.goods.payment.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import com.goods.payment.domain.entity.CardTransaction;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("CardPaymentGroup 테스트")
class CardPaymentGroupTest {

    private final LocalDateTime now = LocalDateTime.of(2026, 1, 1, 10, 0);
    private final UUID orderId = UUID.randomUUID();
    private final UUID buyerId = UUID.randomUUID();

    private CardTransaction pendingTransaction(UUID groupId, String paymentKey) {
        return CardTransaction.create(
                UUID.randomUUID(), groupId, UUID.randomUUID(), buyerId,
                orderId.toString(), paymentKey, new Money(10_000L), now);
    }

    @Test
    @DisplayName("같은 주문에 승인된 결제가 있으면 대기 결제는 대체된 것이다")
    void isSupersededBy_approvedPaymentExists_returnsTrue() {
        CardPaymentGroup pending = new CardPaymentGroup(List.of(pendingTransaction(UUID.randomUUID(), "key-1")));
        CardTransaction approved = pendingTransaction(UUID.randomUUID(), "key-2");
        approved.approve("key-2", new Money(10_000L), now.plusMinutes(1));

        assertThat(pending.isSupersededBy(List.of(approved))).isTrue();
    }

    @Test
    @DisplayName("승인된 결제가 없으면 대체되지 않았다")
    void isSupersededBy_noApprovedPayment_returnsFalse() {
        CardPaymentGroup pending = new CardPaymentGroup(List.of(pendingTransaction(UUID.randomUUID(), "key-1")));

        assertThat(pending.isSupersededBy(List.of(pendingTransaction(UUID.randomUUID(), "key-2")))).isFalse();
    }
}
