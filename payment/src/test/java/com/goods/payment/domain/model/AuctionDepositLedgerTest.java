package com.goods.payment.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import com.goods.payment.common.exception.ErrorCode;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletFixture;
import com.goods.payment.domain.entity.WalletTransaction;
import com.goods.payment.domain.enumtype.WalletTransactionType;
import com.goods.payment.domain.model.AuctionDepositLedger.BidFeeOutcome;
import com.goods.payment.domain.service.IdGenerator;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("AuctionDepositLedger 테스트")
class AuctionDepositLedgerTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 1, 12, 0);

    private final UUID auctionId = UUID.randomUUID();
    private final UUID bidderA = UUID.randomUUID();
    private final UUID bidderB = UUID.randomUUID();

    private Wallet wallet(UUID memberId, long balance) {
        return WalletFixture.withBalance(UUID.randomUUID(), memberId, balance, NOW);
    }

    private Money won(long value) {
        return new Money(value);
    }

    @Test
    @DisplayName("연속 입찰이면 마지막 입찰만 최종 HELD로 남고 이전 입찰자 잔액은 원래대로 돌아온다")
    void place_consecutiveBids_onlyLastStaysHeld() {
        Wallet walletA = wallet(bidderA, 10_000);
        Wallet walletB = wallet(bidderB, 10_000);
        AuctionDepositLedger ledger = AuctionDepositLedger.open(List.of(walletA, walletB), List.of(), new IdGenerator());

        ledger.place(UUID.randomUUID(), auctionId, bidderA, won(1_000), NOW);
        UUID lastBidId = UUID.randomUUID();
        ledger.place(lastBidId, auctionId, bidderB, won(2_000), NOW);

        assertThat(walletA.getBalance()).isEqualTo(new Money(10000));
        assertThat(walletB.getBalance()).isEqualTo(new Money(8000));
        assertThat(ledger.finalHolds()).hasSize(1);
        assertThat(ledger.finalHolds().get(0).bidId()).isEqualTo(lastBidId);
        assertThat(ledger.openingRefunds()).isEmpty();
    }

    @Test
    @DisplayName("잔액이 모자라면 실패로 응답하고 아무것도 바꾸지 않는다")
    void place_insufficientBalance_failsWithoutChange() {
        Wallet walletA = wallet(bidderA, 500);
        AuctionDepositLedger ledger = AuctionDepositLedger.open(List.of(walletA), List.of(), new IdGenerator());

        BidFeeOutcome outcome = ledger.place(UUID.randomUUID(), auctionId, bidderA, won(1_000), NOW);

        assertThat(outcome.isSucceeded()).isFalse();
        assertThat(outcome.failure().getErrorCode()).isEqualTo(ErrorCode.INSUFFICIENT_WALLET_BALANCE);
        assertThat(walletA.getBalance()).isEqualTo(new Money(500));
        assertThat(ledger.finalHolds()).isEmpty();
    }

    @Test
    @DisplayName("지갑이 없으면 WALLET_NOT_FOUND로 실패한다")
    void place_walletMissing_failsWithWalletNotFound() {
        AuctionDepositLedger ledger = AuctionDepositLedger.open(List.of(), List.of(), new IdGenerator());

        BidFeeOutcome outcome = ledger.place(UUID.randomUUID(), auctionId, bidderA, won(1_000), NOW);

        assertThat(outcome.failure().getErrorCode()).isEqualTo(ErrorCode.WALLET_NOT_FOUND);
    }

    @Test
    @DisplayName("같은 입찰자의 재입찰은 이전 보증금이 환불될 금액까지 더해 잔액을 판단한다")
    void place_sameBidderRebid_countsPendingRefund() {
        Wallet walletA = wallet(bidderA, 1_500);
        AuctionDepositLedger ledger = AuctionDepositLedger.open(List.of(walletA), List.of(), new IdGenerator());
        ledger.place(UUID.randomUUID(), auctionId, bidderA, won(1_000), NOW);

        BidFeeOutcome outcome = ledger.place(UUID.randomUUID(), auctionId, bidderA, won(1_500), NOW);

        assertThat(outcome.isSucceeded()).isTrue();
        assertThat(walletA.getBalance()).isEqualTo(new Money(0));
    }

    @ParameterizedTest
    @ValueSource(longs = {1_999, 2_000})
    void 잡힌_보증금보다_크지_않은_요청은_거절하고_최고_입찰자의_보증금을_유지한다(long lowerFee) {
        Wallet walletA = wallet(bidderA, 10_000);
        Wallet walletB = wallet(bidderB, 10_000);
        AuctionDepositLedger ledger = AuctionDepositLedger.open(List.of(walletA, walletB), List.of(), new IdGenerator());
        UUID highestBidId = UUID.randomUUID();
        ledger.place(highestBidId, auctionId, bidderA, won(2_000), NOW);

        BidFeeOutcome outcome = ledger.place(UUID.randomUUID(), auctionId, bidderB, won(lowerFee), NOW);

        assertThat(outcome.failure().getErrorCode()).isEqualTo(ErrorCode.AUCTION_DEPOSIT_NOT_HIGHER);
        assertThat(ledger.finalHolds()).extracting(hold -> hold.bidId()).containsExactly(highestBidId);
        assertThat(walletA.getBalance()).isEqualTo(won(8_000));
        assertThat(walletB.getBalance()).isEqualTo(won(10_000));
    }

    @Test
    void 이미_보증금이_잡힌_입찰의_중복_요청은_잔액을_바꾸지_않고_성공한다() {
        Wallet walletA = wallet(bidderA, 10_000);
        AuctionDepositLedger ledger = AuctionDepositLedger.open(List.of(walletA), List.of(), new IdGenerator());
        UUID bidId = UUID.randomUUID();
        ledger.place(bidId, auctionId, bidderA, won(2_000), NOW);

        BidFeeOutcome outcome = ledger.place(bidId, auctionId, bidderA, won(2_000), NOW);

        assertThat(outcome.isSucceeded()).isTrue();
        assertThat(ledger.finalHolds()).hasSize(1);
        assertThat(walletA.getBalance()).isEqualTo(won(8_000));
    }

    @Test
    void 최종_HELD의_원장_기록에는_묶은_뒤의_잔액이_남는다() {
        Wallet walletA = wallet(bidderA, 10_000);
        Wallet walletB = wallet(bidderB, 10_000);
        AuctionDepositLedger ledger = AuctionDepositLedger.open(List.of(walletA, walletB), List.of(), new IdGenerator());
        ledger.place(UUID.randomUUID(), auctionId, bidderA, won(1_000), NOW);

        ledger.place(UUID.randomUUID(), auctionId, bidderB, won(2_000), NOW);

        WalletTransaction holdTransaction = ledger.finalHolds().get(0).holdTransaction();
        assertThat(holdTransaction.getTransactionType()).isEqualTo(WalletTransactionType.AUCTION_DEPOSIT_HOLD);
        assertThat(holdTransaction.getAmount()).isEqualTo(-2000L);
        assertThat(holdTransaction.getBalanceAfter()).isEqualTo(new Money(8000L));
    }
}
