package com.goods.settlement.infrastructure.scheduler;

import com.goods.settlement.application.service.SettlementPayoutService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class SettlementPayoutRecoveryScheduler {

    private final SettlementPayoutService settlementPayoutService;

    @Scheduled(
            cron = "${settlement.batch.payout-recovery.cron:0 */10 * * * *}",
            zone = "${settlement.batch.payout-recovery.zone:Asia/Seoul}"
    )
    public void recoverPayouts() {
        int retriedCount = settlementPayoutService.retryAutoRetryablePayouts();
        int recoveredCount = settlementPayoutService.recoverStalePayouts();

        log.info("Settlement payout recovery finished. retried={}, recovered={}", retriedCount, recoveredCount);
    }
}
