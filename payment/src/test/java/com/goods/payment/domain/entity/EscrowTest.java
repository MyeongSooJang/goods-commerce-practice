package com.goods.payment.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.payment.domain.enumtype.EscrowStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EscrowTest {

    private static final LocalDateTime HELD_AT = LocalDateTime.of(2026, 4, 1, 10, 0);
    private static final LocalDateTime LATER = HELD_AT.plusDays(1);

    private BigDecimal won(long value) {
        return BigDecimal.valueOf(value);
    }

    private Escrow heldEscrow(long amount) {
        return Escrow.hold(
                UUID.randomUUID(),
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
    void 일부_환불하면_남은_금액이_줄고_보관_상태를_유지한다() {
        Escrow escrow = heldEscrow(12_000L);

        escrow.refund(won(5_000L), LATER);

        assertThat(escrow.getEscrowStatus()).isEqualTo(EscrowStatus.HELD);
        assertThat(escrow.getAmount()).isEqualTo(won(7_000L));
        assertThat(escrow.getOriginalAmount()).isEqualTo(won(12_000L));
    }

    @Test
    void 남은_금액을_모두_환불하면_REFUNDED가_된다() {
        Escrow escrow = heldEscrow(12_000L);

        escrow.refund(won(12_000L), LATER);

        assertThat(escrow.getEscrowStatus()).isEqualTo(EscrowStatus.REFUNDED);
        assertThat(escrow.getAmount()).isZero();
    }

    @Test
    void 두_번에_나눠_전액을_환불하면_두_번째에_REFUNDED가_된다() {
        Escrow escrow = heldEscrow(12_000L);

        escrow.refund(won(5_000L), LATER);
        escrow.refund(won(7_000L), LATER.plusHours(1));

        assertThat(escrow.getEscrowStatus()).isEqualTo(EscrowStatus.REFUNDED);
    }

    @Test
    void 남은_금액보다_많이_환불할_수_없다() {
        Escrow escrow = heldEscrow(12_000L);
        escrow.refund(won(5_000L), LATER);

        assertThatThrownBy(() -> escrow.refund(won(7_001L), LATER.plusHours(1)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("환불 금액이 에스크로 금액을 초과합니다.");
        assertThat(escrow.getAmount()).isEqualTo(won(7_000L));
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

        assertThatThrownBy(() -> escrow.refund(won(1_000L), LATER.plusDays(1)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(escrow.getAmount()).isEqualTo(won(12_000L));
    }

    @Test
    void 전액_환불된_에스크로는_다시_환불할_수_없다() {
        Escrow escrow = heldEscrow(12_000L);
        escrow.refund(won(12_000L), LATER);

        assertThatThrownBy(() -> escrow.refund(won(1_000L), LATER.plusDays(1)))
                .isInstanceOf(IllegalStateException.class);
    }
}
