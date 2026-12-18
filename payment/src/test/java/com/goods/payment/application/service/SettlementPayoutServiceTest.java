package com.goods.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.goods.payment.application.dto.SettlementDepositCommand;
import com.goods.payment.application.dto.SettlementPayoutCommand;
import com.goods.payment.application.port.PaymentEventPort;
import com.goods.payment.application.service.fake.InMemoryWalletRepository;
import com.goods.payment.application.service.fake.InMemoryWalletTransactionRepository;
import com.goods.payment.application.service.fake.SequentialIdGenerator;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletFixture;
import com.goods.payment.domain.entity.WalletTransaction;
import com.goods.payment.domain.enumtype.WalletTransactionReferenceType;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.service.TimeProvider;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SettlementPayoutServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 18, 12, 0, 0);

    private final InMemoryWalletRepository walletRepository = new InMemoryWalletRepository();
    private final InMemoryWalletTransactionRepository walletTransactionRepository = new InMemoryWalletTransactionRepository();
    private final SequentialIdGenerator idGenerator = new SequentialIdGenerator();
    private final PaymentEventPort paymentEventPort = mock(PaymentEventPort.class);
    private final TimeProvider timeProvider = () -> NOW;

    private final SettlementPayoutService settlementPayoutService = new SettlementPayoutService(
            new WalletCreateService(walletRepository, idGenerator),
            walletRepository,
            walletTransactionRepository,
            paymentEventPort,
            idGenerator,
            timeProvider);

    @Test
    void 정산금을_입금하면_판매자_지갑_잔액이_늘고_정산_원장이_남는다() {
        UUID sellerId = UUID.randomUUID();
        UUID settlementId = UUID.randomUUID();
        walletRepository.save(WalletFixture.withBalance(UUID.randomUUID(), sellerId, 1_000L, NOW));

        settlementPayoutService.deposit(new SettlementDepositCommand(settlementId, sellerId, 5_000L));

        Wallet sellerWallet = walletRepository.findByMemberId(sellerId).orElseThrow();
        assertThat(sellerWallet.getBalance()).isEqualTo(new Money(6_000L));
        assertThat(walletTransactionRepository.all()).hasSize(1);
        WalletTransaction settlementTransaction = walletTransactionRepository.all().get(0);
        assertThat(settlementTransaction.getReferenceId()).isEqualTo(settlementId);
        assertThat(settlementTransaction.getReferenceType()).isEqualTo(WalletTransactionReferenceType.SETTLEMENT);
    }

    @Test
    void 이미_입금한_정산의_요청이_다시_오면_잔액을_다시_늘리지_않는다() {
        UUID sellerId = UUID.randomUUID();
        walletRepository.save(WalletFixture.withBalance(UUID.randomUUID(), sellerId, 1_000L, NOW));
        SettlementDepositCommand command = new SettlementDepositCommand(UUID.randomUUID(), sellerId, 5_000L);
        settlementPayoutService.deposit(command);

        settlementPayoutService.deposit(command);

        Wallet sellerWallet = walletRepository.findByMemberId(sellerId).orElseThrow();
        assertThat(sellerWallet.getBalance()).isEqualTo(new Money(6_000L));
        assertThat(walletTransactionRepository.all()).hasSize(1);
    }

    @Test
    void 지갑이_없는_판매자에게_입금하면_지갑을_만들어_입금한다() {
        UUID sellerId = UUID.randomUUID();

        settlementPayoutService.deposit(new SettlementDepositCommand(UUID.randomUUID(), sellerId, 5_000L));

        Wallet sellerWallet = walletRepository.findByMemberId(sellerId).orElseThrow();
        assertThat(sellerWallet.getBalance()).isEqualTo(new Money(5_000L));
    }

    @Test
    void 옛_지급_요청_이벤트를_처리하면_입금하고_성공을_알린다() {
        UUID sellerId = UUID.randomUUID();
        walletRepository.save(WalletFixture.withBalance(UUID.randomUUID(), sellerId, 1_000L, NOW));
        SettlementPayoutCommand command = new SettlementPayoutCommand(UUID.randomUUID(), UUID.randomUUID(), sellerId, 5_000L);

        settlementPayoutService.payout(command);

        Wallet sellerWallet = walletRepository.findByMemberId(sellerId).orElseThrow();
        assertThat(sellerWallet.getBalance()).isEqualTo(new Money(6_000L));
        verify(paymentEventPort).announceSettlementPayoutSucceeded(command, NOW);
    }
}
