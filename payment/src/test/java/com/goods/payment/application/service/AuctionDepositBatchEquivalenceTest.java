package com.goods.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.goods.payment.application.dto.AuctionDepositCommand;
import com.goods.payment.application.service.fake.InMemoryAuctionDepositRepository;
import com.goods.payment.application.service.fake.InMemoryWalletRepository;
import com.goods.payment.application.service.fake.InMemoryWalletTransactionRepository;
import com.goods.payment.common.exception.CustomException;
import com.goods.payment.domain.entity.AuctionDeposit;
import com.goods.payment.domain.entity.WalletFixture;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.model.AuctionDepositLedger.BidFeeOutcome;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("배치 처리는 순차 처리와 같은 결과를 낸다")
class AuctionDepositBatchEquivalenceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 1, 12, 0);

    private final UUID auction1 = new UUID(1, 1);
    private final UUID auction2 = new UUID(1, 2);
    private final UUID bidderA = new UUID(2, 1);
    private final UUID bidderB = new UUID(2, 2);
    private final UUID bidderC = new UUID(2, 3);

    /** 같은 초기 상태에서 시작하는 독립된 세계. 기존 순차 서비스와 새 배치 서비스를 모두 가진다. */
    private class World {
        final InMemoryWalletRepository wallets = new InMemoryWalletRepository();
        final InMemoryWalletTransactionRepository transactions = new InMemoryWalletTransactionRepository();
        final InMemoryAuctionDepositRepository deposits = new InMemoryAuctionDepositRepository();
        final AtomicLong sequence = new AtomicLong();
        final AuctionDepositService sequential;
        final AuctionDepositBatchService batch;

        World(Map<UUID, Long> balances) {
            balances.forEach((memberId, balance) -> wallets.save(WalletFixture.withBalance(
                    new UUID(9, memberId.getLeastSignificantBits()), memberId, balance, NOW)));
            sequential = new AuctionDepositService(wallets, transactions, deposits, this::nextId, () -> NOW);
            batch = new AuctionDepositBatchService(wallets, transactions, deposits, this::nextId, () -> NOW);
        }

        private UUID nextId() {
            return new UUID(7, sequence.incrementAndGet());
        }

        /** 기존 순차 처리: 한 건씩 처리하고, 실패 코드는 예외에서 얻는다. */
        List<String> runSequentially(List<AuctionDepositCommand> commands) {
            List<String> results = new ArrayList<>();
            for (AuctionDepositCommand command : commands) {
                results.add(sequentialResultOf(command));
            }
            return results;
        }

        private String sequentialResultOf(AuctionDepositCommand command) {
            try {
                sequential.processAuctionDeposit(command);
                return "OK";
            } catch (CustomException e) {
                return e.getErrorCode().name();
            }
        }

        List<String> runAsBatch(List<AuctionDepositCommand> commands) {
            return batch.processBatch(commands).stream().map(this::describe).toList();
        }

        private String describe(BidFeeOutcome outcome) {
            return outcome.isSucceeded() ? "OK" : outcome.failure().getErrorCode().name();
        }

        Map<UUID, Money> balances() {
            Map<UUID, Money> balances = new HashMap<>();
            wallets.all().forEach((memberId, wallet) -> balances.put(memberId, wallet.getBalance()));
            return balances;
        }

        /** 경매별 HELD 보증금의 (입찰 ID/금액/묶을 때 원장에 남은 잔액). */
        Map<UUID, String> heldDeposits() {
            Map<UUID, String> held = new HashMap<>();
            deposits.all().values().stream().filter(AuctionDeposit::isHeld).forEach(deposit ->
                    held.put(deposit.getAuctionId(), deposit.getBidId()
                            + "/" + deposit.getDepositAmount().stripTrailingZeros()
                            + "/" + holdBalanceAfter(deposit)));
            return held;
        }

        private BigDecimal holdBalanceAfter(AuctionDeposit deposit) {
            return transactions.all().stream()
                    .filter(transaction -> transaction.getTransactionId().equals(deposit.getHoldWalletTransactionId()))
                    .map(transaction -> transaction.getBalanceAfter().stripTrailingZeros())
                    .findFirst()
                    .orElseThrow();
        }
    }

    private AuctionDepositCommand bid(UUID auctionId, UUID bidderId, long fee) {
        return new AuctionDepositCommand(UUID.randomUUID(), auctionId, bidderId, BigDecimal.valueOf(fee));
    }

    private Map<UUID, Long> balances(long a, long b, long c) {
        return Map.of(bidderA, a, bidderB, b, bidderC, c);
    }

    /** setup은 두 세계에 똑같이 순차로 적용해 "묶음 시작 전 상태"를 만들고, commands만 방식을 달리해 비교한다. */
    private void assertSameResult(Map<UUID, Long> initialBalances, List<AuctionDepositCommand> setup,
                                  List<AuctionDepositCommand> commands) {
        World sequentialWorld = new World(initialBalances);
        World batchWorld = new World(initialBalances);
        sequentialWorld.runSequentially(setup);
        batchWorld.runSequentially(setup);

        List<String> expected = sequentialWorld.runSequentially(commands);
        List<String> actual = batchWorld.runAsBatch(commands);

        assertThat(actual).isEqualTo(expected);
        assertThat(batchWorld.balances()).isEqualTo(sequentialWorld.balances());
        assertThat(batchWorld.heldDeposits()).isEqualTo(sequentialWorld.heldDeposits());
    }

    @Test
    @DisplayName("같은 경매에 서로 다른 입찰자가 연속으로 입찰한다")
    void differentBiddersInSameAuction() {
        assertSameResult(balances(100_000, 100_000, 100_000), List.of(),
                List.of(bid(auction1, bidderA, 1_000), bid(auction1, bidderB, 2_000), bid(auction1, bidderC, 3_000)));
    }

    @Test
    @DisplayName("같은 입찰자가 연속으로 재입찰한다")
    void sameBidderRebids() {
        assertSameResult(balances(5_000, 100_000, 100_000), List.of(),
                List.of(bid(auction1, bidderA, 2_000), bid(auction1, bidderA, 4_000), bid(auction1, bidderA, 5_000)));
    }

    @Test
    @DisplayName("중간에 잔액이 모자란 입찰이 있어도 이후 입찰은 계속 처리된다")
    void insufficientBalanceInTheMiddle() {
        assertSameResult(balances(100_000, 1_500, 100_000), List.of(),
                List.of(bid(auction1, bidderA, 1_000), bid(auction1, bidderB, 2_000), bid(auction1, bidderC, 3_000)));
    }

    @Test
    @DisplayName("묶음 시작 전에 DB에 HELD가 있으면 그 보증금을 환불한다")
    void openingHeldDepositIsRefunded() {
        assertSameResult(balances(100_000, 100_000, 100_000), List.of(bid(auction1, bidderA, 1_000)),
                List.of(bid(auction1, bidderB, 2_000), bid(auction1, bidderC, 3_000)));
    }

    @Test
    @DisplayName("여러 경매가 섞여 있어도 경매별로 독립적으로 처리된다")
    void interleavedAuctions() {
        assertSameResult(balances(100_000, 100_000, 100_000), List.of(),
                List.of(bid(auction1, bidderA, 1_000), bid(auction2, bidderB, 2_000),
                        bid(auction1, bidderC, 3_000), bid(auction2, bidderA, 4_000)));
    }

    @Test
    @DisplayName("지갑이 없는 입찰자의 요청은 WALLET_NOT_FOUND로 실패하고 나머지는 처리된다")
    void walletMissing() {
        assertSameResult(Map.of(bidderA, 100_000L, bidderB, 100_000L), List.of(),
                List.of(bid(auction1, bidderA, 1_000), bid(auction1, bidderC, 2_000), bid(auction1, bidderB, 3_000)));
    }

    @ParameterizedTest(name = "seed={0}")
    @ValueSource(longs = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20})
    @DisplayName("무작위 입찰 열도 순차 처리와 같은 결과를 낸다")
    void randomSequences(long seed) {
        assertSameResult(balances(20_000, 15_000, 30_000), randomBids(seed, 3), randomBids(seed + 1_000, 40));
    }

    private List<AuctionDepositCommand> randomBids(long seed, int size) {
        Random random = new Random(seed);
        List<UUID> auctions = List.of(auction1, auction2);
        List<UUID> bidders = List.of(bidderA, bidderB, bidderC);
        List<AuctionDepositCommand> commands = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            commands.add(bid(auctions.get(random.nextInt(2)), bidders.get(random.nextInt(3)),
                    1_000L * (1 + random.nextInt(8))));
        }
        return commands;
    }
}
