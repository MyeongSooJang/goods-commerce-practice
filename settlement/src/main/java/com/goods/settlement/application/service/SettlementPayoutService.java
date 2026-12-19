package com.goods.settlement.application.service;

import com.goods.settlement.application.port.PaymentPort;
import com.goods.settlement.common.exception.CustomException;
import com.goods.settlement.common.exception.ErrorCode;
import com.goods.settlement.common.exception.PayoutFailedException;
import com.goods.settlement.domain.entity.Settlement;
import com.goods.settlement.domain.enumtype.PayoutFailureReason;
import com.goods.settlement.domain.enumtype.SettlementStatus;
import com.goods.settlement.domain.repository.SettlementRepository;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
public class SettlementPayoutService {

    private static final Duration STALE_PROCESSING_TIMEOUT = Duration.ofMinutes(5);

    private final SettlementRepository settlementRepository;
    private final PaymentPort paymentPort;
    private final TransactionTemplate transactionTemplate;

    public void payout(UUID settlementId) {
        Settlement settlement = findSettlement(settlementId);
        try {
            paymentPort.depositSettlement(settlement);
        } catch (PayoutFailedException exception) {
            log.warn("[PayoutFailed] settlementId={} reason={}", settlementId, exception.getFailureReason(), exception);
            failSettlement(settlementId, exception.getFailureReason());
            return;
        }
        completeSettlement(settlementId);
    }

    public int retryAutoRetryablePayouts() {
        List<UUID> settlementIds = settlementRepository.findAllBySettlementStatus(SettlementStatus.FAILED).stream()
                .filter(Settlement::isAutoRetryable)
                .map(Settlement::getSettlementId)
                .toList();
        settlementIds.forEach(this::retryAutomatically);
        return settlementIds.size();
    }

    public int recoverStalePayouts() {
        LocalDateTime staleBefore = LocalDateTime.now().minus(STALE_PROCESSING_TIMEOUT);
        List<UUID> settlementIds = settlementRepository
                .findAllBySettlementStatusAndUpdatedAtBefore(SettlementStatus.PROCESSING, staleBefore).stream()
                .map(Settlement::getSettlementId)
                .toList();
        settlementIds.forEach(this::payoutSafely);
        return settlementIds.size();
    }

    public void retryManually(UUID settlementId) {
        transactionTemplate.executeWithoutResult(status -> {
            Settlement settlement = findSettlement(settlementId);
            settlement.retryManually(LocalDateTime.now());
            settlementRepository.save(settlement);
        });
        payout(settlementId);
    }

    private void retryAutomatically(UUID settlementId) {
        try {
            transactionTemplate.executeWithoutResult(status -> {
                Settlement settlement = findSettlement(settlementId);
                settlement.retryAutomatically(LocalDateTime.now());
                settlementRepository.save(settlement);
            });
            payout(settlementId);
            log.info("[PayoutRetryRequested] settlementId={}", settlementId);
        } catch (RuntimeException exception) {
            log.error("[PayoutRetryFailed] settlementId={}", settlementId, exception);
        }
    }

    private void payoutSafely(UUID settlementId) {
        try {
            payout(settlementId);
        } catch (RuntimeException exception) {
            log.error("[PayoutRecoveryFailed] settlementId={}", settlementId, exception);
        }
    }

    private void completeSettlement(UUID settlementId) {
        transactionTemplate.executeWithoutResult(status -> {
            Settlement settlement = findSettlement(settlementId);
            settlement.complete(LocalDateTime.now());
            settlementRepository.save(settlement);
        });
    }

    private void failSettlement(UUID settlementId, PayoutFailureReason failureReason) {
        transactionTemplate.executeWithoutResult(status -> {
            Settlement settlement = findSettlement(settlementId);
            settlement.fail(failureReason, LocalDateTime.now());
            settlementRepository.save(settlement);
        });
    }

    private Settlement findSettlement(UUID settlementId) {
        return settlementRepository.findBySettlementId(settlementId)
                .orElseThrow(() -> new CustomException(
                        ErrorCode.SETTLEMENT_NOT_FOUND,
                        "정산 정보를 찾을 수 없습니다. settlementId=" + settlementId
                ));
    }
}
