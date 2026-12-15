package com.goods.payment.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.payment.domain.enumtype.EscrowStatus;
import com.goods.payment.domain.model.Money;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EscrowTest {

    private static final LocalDateTime HELD_AT = LocalDateTime.of(2026, 4, 1, 10, 0);
    private static final LocalDateTime LATER = HELD_AT.plusDays(1);

    private Money won(long amount) {
        return new Money(amount);
    }

    private Escrow heldEscrow(long amount) {
        return Escrow.hold(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                won(amount),
                HELD_AT
        );
    }

    @Test
    void 보관하면_HELD_상태로_원금과_남은_금액이_같다() {
        Escrow escrow = heldEscrow(12_000L);

        assertThat(escrow.getEscrowStatus()).isEqualTo(EscrowStatus.HELD);
        assertThat(escrow.getAmount()).isEqualTo(won(12_000L));
        assertThat(escrow.getOriginalAmount()).isEqualTo(won(12_000L));
    }

    @Test
    void 보관_금액이_0이면_보관할_수_없다() {
        assertThatThrownBy(() -> heldEscrow(0L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("에스크로 금액은 0보다 커야 합니다.");
    }

    @Test
    void 보관_중인_에스크로는_풀_수_있다() {
        Escrow escrow = heldEscrow(12_000L);

        escrow.release(LATER);

        assertThat(escrow.getEscrowStatus()).isEqualTo(EscrowStatus.RELEASED);
        assertThat(escrow.getReleasedAt()).isEqualTo(LATER);
    }

    @Test
    void 이미_풀린_에스크로는_다시_풀_수_없다() {
        Escrow escrow = heldEscrow(12_000L);
        escrow.release(LATER);

        assertThatThrownBy(() -> escrow.release(LATER.plusDays(1)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 환불된_에스크로는_풀_수_없다() {
        Escrow escrow = heldEscrow(12_000L);
        escrow.refund(won(12_000L), LATER);

        assertThatThrownBy(() -> escrow.release(LATER.plusDays(1)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 남은_금액_전체를_환불하면_REFUNDED가_되고_환불_시각이_남는다() {
        Escrow escrow = heldEscrow(12_000L);

        escrow.refund(won(12_000L), LATER);

        assertThat(escrow.getEscrowStatus()).isEqualTo(EscrowStatus.REFUNDED);
        assertThat(escrow.getAmount()).isEqualTo(Money.ZERO);
        assertThat(escrow.getRefundedAt()).isEqualTo(LATER);
    }

    @Test
    void 남은_금액보다_적게_환불할_수_없다() {
        Escrow escrow = heldEscrow(12_000L);

        assertThatThrownBy(() -> escrow.refund(won(5_000L), LATER))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("에스크로는 남은 금액 전체만 환불할 수 있습니다.");
        assertThat(escrow.getEscrowStatus()).isEqualTo(EscrowStatus.HELD);
        assertThat(escrow.getAmount()).isEqualTo(won(12_000L));
    }

    @Test
    void 남은_금액보다_많이_환불할_수_없다() {
        Escrow escrow = heldEscrow(12_000L);

        assertThatThrownBy(() -> escrow.refund(won(12_001L), LATER))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("환불 금액이 에스크로 금액을 초과합니다.");
        assertThat(escrow.getAmount()).isEqualTo(won(12_000L));
    }

    @Test
    void 환불_금액이_0이면_환불할_수_없다() {
        Escrow escrow = heldEscrow(12_000L);

        assertThatThrownBy(() -> escrow.refund(won(0L), LATER))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void 이미_풀린_에스크로는_환불할_수_없다() {
        Escrow escrow = heldEscrow(12_000L);
        escrow.release(LATER);

        assertThatThrownBy(() -> escrow.refund(won(12_000L), LATER.plusDays(1)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(escrow.getAmount()).isEqualTo(won(12_000L));
    }

    @Test
    void 이미_환불된_에스크로는_다시_환불할_수_없다() {
        Escrow escrow = heldEscrow(12_000L);
        escrow.refund(won(12_000L), LATER);

        assertThatThrownBy(() -> escrow.refund(won(12_000L), LATER.plusDays(1)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 환불을_시작하면_PROCESSING이_되고_금액은_그대로다() {
        Escrow escrow = heldEscrow(12_000L);

        escrow.startRefund();

        assertThat(escrow.getEscrowStatus()).isEqualTo(EscrowStatus.PROCESSING);
        assertThat(escrow.getAmount()).isEqualTo(won(12_000L));
    }

    @Test
    void 처리_중인_에스크로는_환불을_다시_시작할_수_없다() {
        Escrow escrow = heldEscrow(12_000L);
        escrow.startRefund();

        assertThatThrownBy(escrow::startRefund)
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> escrow.validateRefundable(won(12_000L)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 처리_중인_에스크로는_풀_수_없다() {
        Escrow escrow = heldEscrow(12_000L);
        escrow.startRefund();

        assertThatThrownBy(() -> escrow.release(LATER))
                .isInstanceOf(IllegalStateException.class);
        assertThat(escrow.getEscrowStatus()).isEqualTo(EscrowStatus.PROCESSING);
    }

    @Test
    void 처리_중인_에스크로는_환불을_끝내면_REFUNDED가_된다() {
        Escrow escrow = heldEscrow(12_000L);
        escrow.startRefund();

        escrow.refund(won(12_000L), LATER);

        assertThat(escrow.getEscrowStatus()).isEqualTo(EscrowStatus.REFUNDED);
        assertThat(escrow.getAmount()).isEqualTo(Money.ZERO);
        assertThat(escrow.getRefundedAt()).isEqualTo(LATER);
    }

    @Test
    void 환불을_되돌리면_보관_상태로_돌아간다() {
        Escrow escrow = heldEscrow(12_000L);
        escrow.startRefund();

        escrow.cancelRefund();

        assertThat(escrow.getEscrowStatus()).isEqualTo(EscrowStatus.HELD);
        assertThat(escrow.getAmount()).isEqualTo(won(12_000L));
    }

    @Test
    void 처리_중이_아닌_에스크로는_환불을_되돌릴_수_없다() {
        Escrow held = heldEscrow(12_000L);
        Escrow refunded = heldEscrow(12_000L);
        refunded.refund(won(12_000L), LATER);

        assertThatThrownBy(held::cancelRefund)
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(refunded::cancelRefund)
                .isInstanceOf(IllegalStateException.class);
    }
}
