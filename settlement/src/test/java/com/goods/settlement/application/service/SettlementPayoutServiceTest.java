package com.goods.settlement.application.service;

import static com.goods.settlement.domain.entity.SettlementFixture.processingSettlement;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.goods.settlement.application.service.fake.FakePaymentPort;
import com.goods.settlement.application.service.fake.InMemorySettlementRepository;
import com.goods.settlement.common.exception.CustomException;
import com.goods.settlement.common.exception.ErrorCode;
import com.goods.settlement.domain.entity.Settlement;
import com.goods.settlement.domain.enumtype.PayoutFailureReason;
import com.goods.settlement.domain.enumtype.SettlementStatus;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class SettlementPayoutServiceTest {

    private final InMemorySettlementRepository settlementRepository = new InMemorySettlementRepository();
    private final FakePaymentPort paymentPort = new FakePaymentPort();

    private final SettlementPayoutService settlementPayoutService = new SettlementPayoutService(
            settlementRepository,
            paymentPort,
            new TransactionTemplate(mock(PlatformTransactionManager.class)));

    private final UUID sellerId = UUID.randomUUID();

    @Test
    void 재시도할_수_있는_사유로_실패한_정산만_다시_지급하고_완료된다() {
        Settlement retryable = failedSettlement(PayoutFailureReason.INTERNAL_ERROR);
        Settlement notRetryable = failedSettlement(PayoutFailureReason.INVALID_PAYOUT_AMOUNT);

        int retriedCount = settlementPayoutService.retryAutoRetryablePayouts();

        assertThat(retriedCount).isEqualTo(1);
        assertThat(retryable.getSettlementStatus()).isEqualTo(SettlementStatus.COMPLETED);
        assertThat(notRetryable.getSettlementStatus()).isEqualTo(SettlementStatus.FAILED);
        assertThat(paymentPort.depositedSettlementIds()).containsExactly(retryable.getSettlementId());
    }

    @Test
    void 재시도에서도_실패하면_다시_실패_상태와_새_사유가_기록된다() {
        Settlement retryable = failedSettlement(PayoutFailureReason.INTERNAL_ERROR);
        paymentPort.failWith(PayoutFailureReason.INVALID_PAYOUT_AMOUNT);

        settlementPayoutService.retryAutoRetryablePayouts();

        assertThat(retryable.getSettlementStatus()).isEqualTo(SettlementStatus.FAILED);
        assertThat(retryable.getLastFailureReason()).isEqualTo("INVALID_PAYOUT_AMOUNT");
    }

    @Test
    void 오래_처리_중으로_남은_정산은_다시_지급해_완료한다() {
        Settlement stale = settlementRepository.save(
                processingSettlement(sellerId, 10_000, LocalDateTime.now().minusMinutes(30)));
        Settlement recent = settlementRepository.save(
                processingSettlement(sellerId, 10_000, LocalDateTime.now().minusMinutes(1)));

        int recoveredCount = settlementPayoutService.recoverStalePayouts();

        assertThat(recoveredCount).isEqualTo(1);
        assertThat(stale.getSettlementStatus()).isEqualTo(SettlementStatus.COMPLETED);
        assertThat(recent.getSettlementStatus()).isEqualTo(SettlementStatus.PROCESSING);
    }

    @Test
    void 수동_재지급은_재시도할_수_없는_사유로_실패한_정산을_다시_지급한다() {
        Settlement failed = failedSettlement(PayoutFailureReason.INVALID_PAYOUT_AMOUNT);

        settlementPayoutService.retryManually(failed.getSettlementId());

        assertThat(failed.getSettlementStatus()).isEqualTo(SettlementStatus.COMPLETED);
    }

    @Test
    void 자동_재시도_대상인_정산은_수동_재지급을_거절하고_지급하지_않는다() {
        Settlement failed = failedSettlement(PayoutFailureReason.INTERNAL_ERROR);

        assertThatThrownBy(() -> settlementPayoutService.retryManually(failed.getSettlementId()))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.MANUAL_RETRY_NOT_ALLOWED);
        assertThat(paymentPort.depositedSettlementIds()).isEmpty();
    }

    private Settlement failedSettlement(PayoutFailureReason failureReason) {
        Settlement settlement = processingSettlement(sellerId, 10_000);
        settlement.fail(failureReason, LocalDateTime.now());
        return settlementRepository.save(settlement);
    }
}
