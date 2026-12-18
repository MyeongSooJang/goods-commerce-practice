package com.goods.settlement.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.goods.settlement.application.dto.SettlementItemCreateCommand;
import com.goods.settlement.application.dto.SettlementRequestCommand;
import com.goods.settlement.application.dto.SettlementRequestResult;
import com.goods.settlement.application.port.PaymentPort;
import com.goods.settlement.common.exception.CustomException;
import com.goods.settlement.common.exception.ErrorCode;
import com.goods.settlement.domain.enumtype.SettlementStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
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

@SpringBootTest
class SettlementRequestIntegrationTest {

    private final UUID sellerId = UUID.randomUUID();

    @Autowired
    private SettlementItemRegistrationService settlementItemRegistrationService;

    @Autowired
    private SettlementRequestService settlementRequestService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private PaymentPort paymentPort;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("delete from settlement.settlement_item where seller_id = ?", sellerId);
        jdbcTemplate.update("delete from settlement.settlement where seller_id = ?", sellerId);
    }

    @Test
    void 판매자가_전체_정산을_요청하면_정산과_항목이_저장되고_지급이_끝나면_완료로_저장된다() {
        registerItem(10_000);
        registerItem(20_000);

        SettlementRequestResult result = settlementRequestService.requestAllSettlement(sellerId);

        assertThat(result.settlement().getSettlementStatus()).isEqualTo(SettlementStatus.COMPLETED);
        String savedStatus = jdbcTemplate.queryForObject(
                "select settlement_status from settlement.settlement where settlement_id = ?",
                String.class,
                result.settlement().getSettlementId());
        Long assignedItemCount = jdbcTemplate.queryForObject(
                "select count(*) from settlement.settlement_item where settlement_id = ? and settlement_item_status = 'ASSIGNED'",
                Long.class,
                result.settlement().getSettlementId());
        BigDecimal settledAmount = jdbcTemplate.queryForObject(
                "select settled_amount from settlement.settlement where settlement_id = ?",
                BigDecimal.class,
                result.settlement().getSettlementId());
        assertThat(savedStatus).isEqualTo("COMPLETED");
        assertThat(assignedItemCount).isEqualTo(2);
        assertThat(settledAmount).isEqualByComparingTo(BigDecimal.valueOf(27_000));
    }

    @Test
    void 같은_항목을_동시에_정산_요청해도_하나의_정산만_만들어지고_한_번만_지급한다() throws Exception {
        registerItem(10_000);
        List<UUID> itemIds = jdbcTemplate.queryForList(
                "select settlement_item_id from settlement.settlement_item where seller_id = ?",
                UUID.class,
                sellerId);
        SettlementRequestCommand command = new SettlementRequestCommand(sellerId, itemIds);

        List<Object> outcomes = requestConcurrently(command, 2);

        long succeeded = outcomes.stream().filter(outcome -> outcome instanceof SettlementRequestResult).count();
        List<CustomException> rejected = outcomes.stream()
                .filter(outcome -> outcome instanceof CustomException)
                .map(CustomException.class::cast)
                .toList();
        Long settlementCount = jdbcTemplate.queryForObject(
                "select count(*) from settlement.settlement where seller_id = ?", Long.class, sellerId);
        assertThat(succeeded).isEqualTo(1);
        assertThat(rejected).hasSize(1);
        assertThat(rejected.getFirst().getErrorCode()).isEqualTo(ErrorCode.SETTLEMENT_ITEM_NOT_REQUESTABLE);
        assertThat(settlementCount).isEqualTo(1);
        verify(paymentPort, times(1)).depositSettlement(any());
    }

    private void registerItem(long grossAmount) {
        settlementItemRegistrationService.registerSettlementItem(new SettlementItemCreateCommand(
                UUID.randomUUID(),
                UUID.randomUUID(),
                sellerId,
                BigDecimal.valueOf(grossAmount),
                LocalDateTime.now().minusDays(1)
        ));
    }

    private List<Object> requestConcurrently(SettlementRequestCommand command, int requestCount) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(requestCount);
        CountDownLatch ready = new CountDownLatch(requestCount);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Object>> futures = new ArrayList<>();
            for (int index = 0; index < requestCount; index++) {
                Callable<Object> request = () -> {
                    ready.countDown();
                    start.await();
                    try {
                        return settlementRequestService.requestSettlement(command);
                    } catch (CustomException exception) {
                        return exception;
                    }
                };
                futures.add(executor.submit(request));
            }
            ready.await();
            start.countDown();
            List<Object> outcomes = new ArrayList<>();
            for (Future<Object> future : futures) {
                outcomes.add(future.get());
            }
            return outcomes;
        } finally {
            executor.shutdownNow();
        }
    }
}
