package com.goods.order.application.service;

import com.goods.order.domain.repository.ClaimRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderRefundRetryScheduler {

    private static final int RETRY_AFTER_MINUTES = 5;

    private final ClaimRepository claimRepository;
    private final OrderRefundService orderRefundService;

    @Scheduled(fixedDelay = 300_000)
    public void retryProcessingRefunds() {
        LocalDateTime threshold = LocalDateTime.now().minusMinutes(RETRY_AFTER_MINUTES);
        List<UUID> refundRequestIds = claimRepository.findRefundRequestIdsProcessingBefore(threshold);
        refundRequestIds.forEach(this::retryRefund);
    }

    private void retryRefund(UUID refundRequestId) {
        try {
            orderRefundService.requestRefund(refundRequestId);
        } catch (RuntimeException e) {
            log.error("환불 재요청에 실패했습니다. 다음 주기에 다시 시도합니다. refundRequestId={}", refundRequestId, e);
        }
    }
}
