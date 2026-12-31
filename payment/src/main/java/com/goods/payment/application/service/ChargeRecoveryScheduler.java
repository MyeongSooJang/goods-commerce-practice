package com.goods.payment.application.service;

import com.goods.payment.domain.repository.ChargeRepository;
import com.goods.payment.domain.service.TimeProvider;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ChargeRecoveryScheduler {

    private static final long STUCK_AFTER_MINUTES = 30;

    private final ChargeRepository chargeRepository;
    private final ConfirmChargeService confirmChargeService;
    private final TimeProvider timeProvider;

    @Scheduled(fixedDelay = 600000)
    public void recoverStuckCharges() {
        LocalDateTime stuckBefore = timeProvider.now().minusMinutes(STUCK_AFTER_MINUTES);
        List<UUID> stuckChargeIds = chargeRepository.findIdsAwaitingConfirmationResultRequestedBefore(stuckBefore);
        for (UUID stuckChargeId : stuckChargeIds) {
            recover(stuckChargeId);
        }
    }

    private void recover(UUID stuckChargeId) {
        try {
            confirmChargeService.recoverPendingCharge(stuckChargeId);
        } catch (RuntimeException exception) {
            log.error("멈춘 충전 복구에 실패했습니다. 다음 주기에 다시 시도합니다. chargeId={}", stuckChargeId, exception);
        }
    }
}
