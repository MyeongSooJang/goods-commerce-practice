package com.goods.payment.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import com.goods.payment.domain.entity.Escrow;
import com.goods.payment.domain.enumtype.EscrowEventType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EscrowEventsTest {

    private static final LocalDateTime HELD_AT = LocalDateTime.of(2026, 12, 8, 10, 0);

    private final UUID orderId = UUID.randomUUID();
    private final UUID sellerMemberId = UUID.randomUUID();

    private Money money(long amount) {
        return new Money(amount);
    }

    private Escrow heldEscrow(long heldAmount) {
        return Escrow.hold(UUID.randomUUID(), orderId, UUID.randomUUID(), sellerMemberId, money(heldAmount), HELD_AT);
    }

    @Test
    void 보관만_된_에스크로의_사건은_보관_한_줄이다() {
        Escrow escrow = heldEscrow(22_000L);

        List<EscrowEvent> events = new EscrowEvents(List.of(escrow)).getEvents();

        assertThat(events).hasSize(1);
        assertThat(events.getFirst().eventType()).isEqualTo(EscrowEventType.HOLD);
        assertThat(events.getFirst().changedAmount()).isEqualTo(money(22_000L));
        assertThat(events.getFirst().beforeAmount()).isEqualTo(Money.ZERO);
        assertThat(events.getFirst().afterAmount()).isEqualTo(money(22_000L));
        assertThat(events.getFirst().occurredAt()).isEqualTo(HELD_AT);
    }

    @Test
    void 환불된_에스크로의_사건은_보관과_환불_두_줄이고_환불_뒤_금액은_0이다() {
        Escrow escrow = heldEscrow(22_000L);
        LocalDateTime refundedAt = HELD_AT.plusDays(2);
        escrow.refund(money(22_000L), refundedAt);

        List<EscrowEvent> events = new EscrowEvents(List.of(escrow)).getEvents();

        assertThat(events).extracting(EscrowEvent::eventType)
                .containsExactly(EscrowEventType.HOLD, EscrowEventType.REFUND);
        EscrowEvent refundEvent = events.get(1);
        assertThat(refundEvent.changedAmount()).isEqualTo(money(22_000L));
        assertThat(refundEvent.beforeAmount()).isEqualTo(money(22_000L));
        assertThat(refundEvent.afterAmount()).isEqualTo(Money.ZERO);
        assertThat(refundEvent.occurredAt()).isEqualTo(refundedAt);
    }

    @Test
    void 정산_완료된_에스크로의_사건은_보관과_정산_완료_두_줄이다() {
        Escrow escrow = heldEscrow(22_000L);
        LocalDateTime releasedAt = HELD_AT.plusDays(7);
        escrow.release(releasedAt);

        List<EscrowEvent> events = new EscrowEvents(List.of(escrow)).getEvents();

        assertThat(events).extracting(EscrowEvent::eventType)
                .containsExactly(EscrowEventType.HOLD, EscrowEventType.RELEASE);
        assertThat(events.get(1).changedAmount()).isEqualTo(money(22_000L));
        assertThat(events.get(1).occurredAt()).isEqualTo(releasedAt);
        assertThat(events.get(1).description()).doesNotContain("경매 보증금");
    }

    @Test
    void 보증금이_합쳐진_정산_완료_사건은_합친_금액이고_보증금_포함을_알린다() {
        Escrow escrow = heldEscrow(99_000L);
        escrow.addAuctionDeposit(money(11_000L));
        escrow.release(HELD_AT.plusDays(7));

        List<EscrowEvent> events = new EscrowEvents(List.of(escrow)).getEvents();

        assertThat(events.get(0).changedAmount()).isEqualTo(money(99_000L));
        assertThat(events.get(1).changedAmount()).isEqualTo(money(110_000L));
        assertThat(events.get(1).description()).contains("경매 보증금 포함");
    }

    @Test
    void 사건의_ID는_같은_에스크로에서_항상_같고_사건마다_다르다() {
        Escrow escrow = heldEscrow(22_000L);
        escrow.refund(money(22_000L), HELD_AT.plusDays(1));

        List<EscrowEvent> firstEvents = new EscrowEvents(List.of(escrow)).getEvents();
        List<EscrowEvent> secondEvents = new EscrowEvents(List.of(escrow)).getEvents();

        assertThat(firstEvents).extracting(EscrowEvent::eventId)
                .containsExactlyElementsOf(secondEvents.stream().map(EscrowEvent::eventId).toList())
                .doesNotHaveDuplicates();
    }

    @Test
    void 여러_에스크로의_사건은_시각_순으로_섞여_나온다() {
        Escrow firstEscrow = heldEscrow(22_000L);
        Escrow secondEscrow = heldEscrow(28_000L);
        firstEscrow.refund(money(22_000L), HELD_AT.plusDays(1));

        List<EscrowEvent> events = new EscrowEvents(List.of(firstEscrow, secondEscrow)).getEvents();

        assertThat(events).extracting(EscrowEvent::occurredAt).isSorted();
        assertThat(events.getLast().eventType()).isEqualTo(EscrowEventType.REFUND);
    }
}
