package com.goods.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.goods.payment.application.dto.SettlementDepositCommand;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletFixture;
import com.goods.payment.domain.repository.WalletRepository;
import com.goods.payment.domain.service.CardConfirmResultEventPublisher;
import com.goods.payment.domain.service.OrderPaymentValidationGateway;
import com.goods.payment.domain.service.OrderRefundNotificationGateway;
import com.goods.payment.domain.service.TossPaymentGateway;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
class SettlementPayoutConcurrencyTest {

    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 19, 10, 0);
    private static final int CONCURRENT_REQUESTS = 5;

    @Autowired
    private SettlementPayoutService settlementPayoutService;

    @Autowired
    private WalletRepository walletRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private TossPaymentGateway tossPaymentGateway;

    @MockitoBean
    private OrderPaymentValidationGateway orderPaymentValidationGateway;

    @MockitoBean
    private OrderRefundNotificationGateway orderRefundNotificationGateway;

    @MockitoBean
    private CardConfirmResultEventPublisher cardConfirmResultEventPublisher;

    @Test
    void 같은_정산의_입금_요청이_동시에_와도_한_번만_입금하고_모두_성공한다() throws Exception {
        UUID sellerId = sellerWithBalance(1_000L);
        UUID settlementId = UUID.randomUUID();
        List<SettlementDepositCommand> commands = new ArrayList<>();
        for (int i = 0; i < CONCURRENT_REQUESTS; i++) {
            commands.add(new SettlementDepositCommand(settlementId, sellerId, 5_000L));
        }

        depositConcurrently(commands);

        assertThat(balanceOf(sellerId)).isEqualTo(6_000L);
        assertThat(settlementLedgerCount(settlementId)).isEqualTo(1);
    }

    @Test
    void 같은_판매자의_서로_다른_정산이_동시에_입금되어도_잔액이_덮어써지지_않는다() throws Exception {
        UUID sellerId = sellerWithBalance(1_000L);
        List<SettlementDepositCommand> commands = new ArrayList<>();
        for (int i = 0; i < CONCURRENT_REQUESTS; i++) {
            commands.add(new SettlementDepositCommand(UUID.randomUUID(), sellerId, 5_000L));
        }

        depositConcurrently(commands);

        assertThat(balanceOf(sellerId)).isEqualTo(1_000L + 5_000L * CONCURRENT_REQUESTS);
    }

    private void depositConcurrently(List<SettlementDepositCommand> commands) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(commands.size());
        List<Future<Void>> futures = new ArrayList<>();
        for (SettlementDepositCommand command : commands) {
            Callable<Void> task = () -> {
                start.await();
                settlementPayoutService.deposit(command);
                return null;
            };
            futures.add(executor.submit(task));
        }

        start.countDown();
        for (Future<Void> future : futures) {
            future.get();
        }
        executor.shutdown();
    }

    private UUID sellerWithBalance(long balance) {
        UUID sellerId = UUID.randomUUID();
        Wallet wallet = WalletFixture.withBalance(UUID.randomUUID(), sellerId, balance, CREATED_AT);
        walletRepository.save(wallet);
        return sellerId;
    }

    private long balanceOf(UUID memberId) {
        return walletRepository.findByMemberId(memberId).orElseThrow().getBalance().amount();
    }

    private int settlementLedgerCount(UUID settlementId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payment.wallet_transaction WHERE reference_type = 'SETTLEMENT' AND reference_id = ?",
                Integer.class, settlementId);
    }
}
