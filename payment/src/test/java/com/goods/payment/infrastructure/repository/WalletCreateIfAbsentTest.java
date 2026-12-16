package com.goods.payment.infrastructure.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.repository.WalletRepository;
import com.goods.payment.domain.service.CardConfirmResultEventPublisher;
import com.goods.payment.domain.service.OrderPaymentValidationGateway;
import com.goods.payment.domain.service.OrderRefundNotificationGateway;
import com.goods.payment.domain.service.TossPaymentGateway;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
class WalletCreateIfAbsentTest {

    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 17, 10, 0);

    @Autowired
    private WalletRepository walletRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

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

    private UUID memberId;

    @AfterEach
    void deleteWallet() {
        if (memberId != null) {
            jdbcTemplate.update("DELETE FROM payment.wallet WHERE member_id = ?", memberId);
        }
    }

    private int countWallets() {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM payment.wallet WHERE member_id = ?", Integer.class, memberId);
    }

    private void createIfAbsent() {
        transactionTemplate.executeWithoutResult(status ->
                walletRepository.createIfAbsent(Wallet.create(UUID.randomUUID(), memberId, CREATED_AT)));
    }

    @Test
    void 같은_회원의_지갑을_두_번_만들어도_하나만_생성된다() {
        memberId = UUID.randomUUID();

        createIfAbsent();
        createIfAbsent();

        assertThat(countWallets()).isEqualTo(1);
    }

    @Test
    void 같은_회원의_지갑을_동시에_만들어도_예외_없이_하나만_생성된다() throws Exception {
        memberId = UUID.randomUUID();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        Callable<Void> task = () -> {
            start.await();
            createIfAbsent();
            return null;
        };
        List<Future<Void>> futures = List.of(executor.submit(task), executor.submit(task));

        start.countDown();
        for (Future<Void> future : futures) {
            future.get();
        }
        executor.shutdown();

        assertThat(countWallets()).isEqualTo(1);
    }
}
