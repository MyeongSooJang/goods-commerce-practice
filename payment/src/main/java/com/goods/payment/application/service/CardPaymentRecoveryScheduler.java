package com.goods.payment.application.service;

import com.goods.payment.domain.repository.CardTransactionRepository;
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
public class CardPaymentRecoveryScheduler {

    private static final long STUCK_AFTER_MINUTES = 30;

    private final CardTransactionRepository cardTransactionRepository;
    private final CardPaymentConfirmService cardPaymentConfirmService;
    private final TimeProvider timeProvider;

    @Scheduled(fixedDelay = 600000)
    public void recoverStuckPayments() {
        LocalDateTime stuckBefore = timeProvider.now().minusMinutes(STUCK_AFTER_MINUTES);
        List<UUID> stuckGroupIds = cardTransactionRepository.findPendingPaymentGroupIdsRequestedBefore(stuckBefore);
        for (UUID stuckGroupId : stuckGroupIds) {
            recover(stuckGroupId);
        }
    }

    private void recover(UUID stuckGroupId) {
        try {
            cardPaymentConfirmService.recoverPendingPayment(stuckGroupId);
        } catch (RuntimeException exception) {
            log.error("멈춘 카드 결제 복구에 실패했습니다. 다음 주기에 다시 시도합니다. transactionGroupId={}", stuckGroupId, exception);
        }
    }
}
