package com.goods.payment.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.payment.domain.enumtype.AuctionDepositForfeitureReason;
import com.goods.payment.domain.enumtype.AuctionDepositStatus;
import com.goods.payment.domain.model.Money;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuctionDepositTest {

    private static final LocalDateTime HELD_AT = LocalDateTime.of(2026, 1, 1, 12, 0);
    private static final LocalDateTime FORFEITED_AT = HELD_AT.plusDays(2);
    private static final LocalDateTime RETURNED_AT = HELD_AT.plusDays(3);

    private static final LocalDateTime APPLIED_AT = HELD_AT.plusDays(5);

    private final UUID bidderId = UUID.randomUUID();

    @Test
    void 보증금을_몰수하면_몰수_상태가_되고_금액과_이유와_시각이_내역에_남는다() {
        AuctionDeposit deposit = heldDeposit();

        AuctionDepositForfeiture forfeiture = forfeit(deposit);

        assertThat(deposit.getStatus()).isEqualTo(AuctionDepositStatus.FORFEITED);
        assertThat(deposit.getUpdatedAt()).isEqualTo(FORFEITED_AT);
        assertThat(forfeiture.getAuctionDepositId()).isEqualTo(deposit.getId());
        assertThat(forfeiture.getBidId()).isEqualTo(deposit.getBidId());
        assertThat(forfeiture.getAuctionId()).isEqualTo(deposit.getAuctionId());
        assertThat(forfeiture.getBidderId()).isEqualTo(bidderId);
        assertThat(forfeiture.getForfeitedAmount()).isEqualTo(new Money(3_000));
        assertThat(forfeiture.getReason()).isEqualTo(AuctionDepositForfeitureReason.UNPAID_AFTER_WIN);
        assertThat(forfeiture.getForfeitedAt()).isEqualTo(FORFEITED_AT);
        assertThat(forfeiture.getReturnedAt()).isNull();
    }

    @Test
    void 몰수된_보증금은_입찰자_지갑으로_돌려줄_수_있다() {
        AuctionDeposit deposit = heldDeposit();
        forfeit(deposit);
        Wallet wallet = walletOf(bidderId);

        deposit.refundTo(wallet,
                         UUID.randomUUID(),
                         RETURNED_AT);

        assertThat(deposit.getStatus()).isEqualTo(AuctionDepositStatus.REFUNDED);
        assertThat(wallet.getBalance()).isEqualTo(new Money(13_000));
    }

    @Test
    void 이미_몰수한_보증금은_다시_몰수할_수_없다() {
        AuctionDeposit deposit = heldDeposit();
        forfeit(deposit);

        assertThatThrownBy(() -> forfeit(deposit))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 반환한_보증금은_몰수할_수_없다() {
        AuctionDeposit deposit = heldDeposit();
        deposit.refundTo(walletOf(bidderId),
                         UUID.randomUUID(),
                         RETURNED_AT);

        assertThatThrownBy(() -> forfeit(deposit))
                .isInstanceOf(IllegalStateException.class);
        assertThat(deposit.getStatus()).isEqualTo(AuctionDepositStatus.REFUNDED);
    }

    @Test
    void 반환한_보증금은_다시_반환할_수_없다() {
        AuctionDeposit deposit = heldDeposit();
        Wallet wallet = walletOf(bidderId);
        deposit.refundTo(wallet,
                         UUID.randomUUID(),
                         RETURNED_AT);

        assertThatThrownBy(() -> deposit.refundTo(wallet,
                                                  UUID.randomUUID(),
                                                  RETURNED_AT))
                .isInstanceOf(IllegalStateException.class);
        assertThat(wallet.getBalance()).isEqualTo(new Money(13_000));
    }

    @Test
    void 몰수된_보증금은_다른_사람의_지갑으로_반환할_수_없다() {
        AuctionDeposit deposit = heldDeposit();
        forfeit(deposit);
        Wallet otherWallet = walletOf(UUID.randomUUID());

        assertThatThrownBy(() -> deposit.refundTo(otherWallet,
                                                  UUID.randomUUID(),
                                                  RETURNED_AT))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(deposit.getStatus()).isEqualTo(AuctionDepositStatus.FORFEITED);
        assertThat(otherWallet.getBalance()).isEqualTo(new Money(10_000));
    }

    @Test
    void 몰수_내역에는_되돌려준_시각을_한_번만_기록한다() {
        AuctionDepositForfeiture forfeiture = forfeit(heldDeposit());
        forfeiture.recordReturn(RETURNED_AT);

        assertThatThrownBy(() -> forfeiture.recordReturn(RETURNED_AT.plusDays(1)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(forfeiture.getReturnedAt()).isEqualTo(RETURNED_AT);
    }

    @Test
    void 보증금을_판매_대금에_합치면_APPLIED가_되고_에스크로_금액이_보증금만큼_늘어난다() {
        AuctionDeposit deposit = heldDeposit();
        Escrow escrow = heldEscrow();

        deposit.applyTo(escrow, bidderId, APPLIED_AT);

        assertThat(deposit.getStatus()).isEqualTo(AuctionDepositStatus.APPLIED);
        assertThat(deposit.getUpdatedAt()).isEqualTo(APPLIED_AT);
        assertThat(escrow.getAmount()).isEqualTo(new Money(30_000));
        assertThat(escrow.getOriginalAmount()).isEqualTo(new Money(27_000));
        assertThat(escrow.hasAuctionDeposit()).isTrue();
    }

    @Test
    void 구매자가_다른_보증금은_합칠_수_없다() {
        AuctionDeposit deposit = heldDeposit();
        Escrow escrow = heldEscrow();

        assertThatThrownBy(() -> deposit.applyTo(escrow, UUID.randomUUID(), APPLIED_AT))
                .isInstanceOf(IllegalStateException.class);
        assertThat(deposit.getStatus()).isEqualTo(AuctionDepositStatus.HELD);
        assertThat(escrow.getAmount()).isEqualTo(new Money(27_000));
    }

    @Test
    void 반환한_보증금은_합칠_수_없다() {
        AuctionDeposit deposit = heldDeposit();
        deposit.refundTo(walletOf(bidderId),
                         UUID.randomUUID(),
                         RETURNED_AT);
        Escrow escrow = heldEscrow();

        assertThatThrownBy(() -> deposit.applyTo(escrow, bidderId, APPLIED_AT))
                .isInstanceOf(IllegalStateException.class);
        assertThat(escrow.getAmount()).isEqualTo(new Money(27_000));
    }

    @Test
    void 몰수한_보증금은_합칠_수_없다() {
        AuctionDeposit deposit = heldDeposit();
        forfeit(deposit);
        Escrow escrow = heldEscrow();

        assertThatThrownBy(() -> deposit.applyTo(escrow, bidderId, APPLIED_AT))
                .isInstanceOf(IllegalStateException.class);
        assertThat(escrow.getAmount()).isEqualTo(new Money(27_000));
    }

    @Test
    void 이미_풀린_에스크로에는_합칠_수_없다() {
        AuctionDeposit deposit = heldDeposit();
        Escrow escrow = heldEscrow();
        escrow.release(HELD_AT.plusHours(1));

        assertThatThrownBy(() -> deposit.applyTo(escrow, bidderId, APPLIED_AT))
                .isInstanceOf(IllegalStateException.class);
        assertThat(deposit.getStatus()).isEqualTo(AuctionDepositStatus.HELD);
        assertThat(escrow.getAmount()).isEqualTo(new Money(27_000));
    }

    @Test
    void 판매_대금에_합친_보증금은_몰수할_수_없다() {
        AuctionDeposit deposit = heldDeposit();
        deposit.applyTo(heldEscrow(), bidderId, APPLIED_AT);

        assertThatThrownBy(() -> forfeit(deposit))
                .isInstanceOf(IllegalStateException.class);
        assertThat(deposit.getStatus()).isEqualTo(AuctionDepositStatus.APPLIED);
    }

    @Test
    void 판매_대금에_합친_보증금은_반환할_수_없다() {
        AuctionDeposit deposit = heldDeposit();
        deposit.applyTo(heldEscrow(), bidderId, APPLIED_AT);
        Wallet wallet = walletOf(bidderId);

        assertThat(deposit.isRefundable()).isFalse();
        assertThatThrownBy(() -> deposit.refundTo(wallet,
                                                  UUID.randomUUID(),
                                                  RETURNED_AT))
                .isInstanceOf(IllegalStateException.class);
        assertThat(wallet.getBalance()).isEqualTo(new Money(10_000));
    }

    private Escrow heldEscrow() {
        return Escrow.hold(UUID.randomUUID(),
                           UUID.randomUUID(),
                           UUID.randomUUID(),
                           UUID.randomUUID(),
                           new Money(27_000),
                           HELD_AT);
    }

    private AuctionDeposit heldDeposit() {
        return AuctionDeposit.hold(UUID.randomUUID(),
                                   UUID.randomUUID(),
                                   UUID.randomUUID(),
                                   bidderId,
                                   new Money(3_000),
                                   UUID.randomUUID(),
                                   HELD_AT);
    }

    private AuctionDepositForfeiture forfeit(AuctionDeposit deposit) {
        return deposit.forfeit(UUID.randomUUID(),
                               AuctionDepositForfeitureReason.UNPAID_AFTER_WIN,
                               FORFEITED_AT);
    }

    private Wallet walletOf(UUID memberId) {
        return WalletFixture.withBalance(UUID.randomUUID(),
                                         memberId,
                                         10_000,
                                         HELD_AT);
    }
}
