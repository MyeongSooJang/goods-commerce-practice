package com.goods.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.goods.payment.application.service.fake.InMemoryAuctionDepositForfeitureRepository;
import com.goods.payment.application.service.fake.InMemoryAuctionDepositRepository;
import com.goods.payment.application.service.fake.InMemoryWalletRepository;
import com.goods.payment.application.service.fake.InMemoryWalletTransactionRepository;
import com.goods.payment.application.service.fake.SequentialIdGenerator;
import com.goods.payment.domain.entity.AuctionDeposit;
import com.goods.payment.domain.entity.AuctionDepositForfeiture;
import com.goods.payment.domain.entity.WalletFixture;
import com.goods.payment.domain.enumtype.AuctionDepositForfeitureReason;
import com.goods.payment.domain.enumtype.AuctionDepositStatus;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.service.TimeProvider;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuctionDepositForfeitureServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 1, 3, 12, 0);

    private final InMemoryAuctionDepositRepository depositRepository = new InMemoryAuctionDepositRepository();
    private final InMemoryAuctionDepositForfeitureRepository forfeitureRepository =
            new InMemoryAuctionDepositForfeitureRepository();
    private final InMemoryWalletRepository walletRepository = new InMemoryWalletRepository();
    private final InMemoryWalletTransactionRepository transactionRepository =
            new InMemoryWalletTransactionRepository();
    private final SequentialIdGenerator idGenerator = new SequentialIdGenerator();
    private final TimeProvider timeProvider = () -> NOW;

    private final AuctionDepositForfeitService forfeitService = new AuctionDepositForfeitService(depositRepository,
                                                                                                 forfeitureRepository,
                                                                                                 idGenerator,
                                                                                                 timeProvider);
    private final AuctionDepositRefundService refundService = new AuctionDepositRefundService(depositRepository,
                                                                                              forfeitureRepository,
                                                                                              walletRepository,
                                                                                              transactionRepository,
                                                                                              idGenerator,
                                                                                              timeProvider);

    private final UUID bidId = UUID.randomUUID();
    private final UUID bidderId = UUID.randomUUID();
    private AuctionDeposit deposit;

    @BeforeEach
    void holdDeposit() {
        deposit = depositRepository.save(AuctionDeposit.hold(UUID.randomUUID(),
                                                             bidId,
                                                             UUID.randomUUID(),
                                                             bidderId,
                                                             new Money(3_000),
                                                             UUID.randomUUID(),
                                                             NOW.minusDays(2)));
        walletRepository.save(WalletFixture.withBalance(UUID.randomUUID(),
                                                        bidderId,
                                                        7_000,
                                                        NOW.minusDays(2)));
    }

    @Test
    void 몰수하면_지갑_거래_없이_몰수_내역이_한_건_남는다() {
        forfeitService.forfeit(bidId);

        assertThat(deposit.getStatus()).isEqualTo(AuctionDepositStatus.FORFEITED);
        assertThat(forfeitureRepository.all())
                .extracting(AuctionDepositForfeiture::getReason, AuctionDepositForfeiture::getForfeitedAt)
                .containsExactly(tuple(AuctionDepositForfeitureReason.UNPAID_AFTER_WIN,
                                       NOW));
        assertThat(balance()).isEqualTo(7_000);
        assertThat(transactionRepository.all()).isEmpty();
    }

    @Test
    void 몰수_요청이_다시_와도_내역은_한_건이다() {
        forfeitService.forfeit(bidId);

        forfeitService.forfeit(bidId);

        assertThat(forfeitureRepository.all()).hasSize(1);
    }

    @Test
    void 반환이_먼저_처리된_보증금은_몰수하지_않는다() {
        refundService.refund(bidId);

        forfeitService.forfeit(bidId);

        assertThat(deposit.getStatus()).isEqualTo(AuctionDepositStatus.REFUNDED);
        assertThat(forfeitureRepository.all()).isEmpty();
        assertThat(balance()).isEqualTo(10_000);
    }

    @Test
    void 몰수_뒤_반환하면_보증금을_입금하고_내역에_되돌려준_시각을_남긴다() {
        forfeitService.forfeit(bidId);

        refundService.refund(bidId);

        assertThat(deposit.getStatus()).isEqualTo(AuctionDepositStatus.REFUNDED);
        assertThat(balance()).isEqualTo(10_000);
        assertThat(transactionRepository.all()).hasSize(1);
        assertThat(forfeitureRepository.all())
                .extracting(AuctionDepositForfeiture::getReturnedAt)
                .containsExactly(NOW);
    }

    @Test
    void 몰수_뒤_반환_요청이_다시_와도_한_번만_입금한다() {
        forfeitService.forfeit(bidId);
        refundService.refund(bidId);

        refundService.refund(bidId);

        assertThat(balance()).isEqualTo(10_000);
        assertThat(transactionRepository.all()).hasSize(1);
    }

    @Test
    void 보증금이_없는_몰수_요청은_아무것도_남기지_않는다() {
        forfeitService.forfeit(UUID.randomUUID());

        assertThat(deposit.getStatus()).isEqualTo(AuctionDepositStatus.HELD);
        assertThat(forfeitureRepository.all()).isEmpty();
    }

    private long balance() {
        return walletRepository.findByMemberId(bidderId).orElseThrow().getBalance().amount();
    }
}
