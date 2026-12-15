package com.goods.payment.application.service;

import com.goods.payment.domain.entity.PaymentRefund;
import com.goods.payment.domain.enumtype.PaymentRefundStatus;
import com.goods.payment.domain.repository.PaymentRefundRepository;
import com.goods.payment.domain.service.TimeProvider;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentRefundRecoveryScheduler {

    private static final long STUCK_AFTER_HOURS = 1;

    private final PaymentRefundRepository paymentRefundRepository;
    private final PaymentRefundService paymentRefundService;
    private final TimeProvider timeProvider;

    @Scheduled(fixedDelay = 600000)
    public void recoverStuckRefunds() {
        LocalDateTime stuckBefore = timeProvider.now().minusHours(STUCK_AFTER_HOURS);
        List<PaymentRefund> stuckRefunds = paymentRefundRepository.findAllByRefundStatusAndUpdatedAtBefore(
                PaymentRefundStatus.PROCESSING,
                stuckBefore
        );
        for (PaymentRefund stuckRefund : stuckRefunds) {
            recover(stuckRefund);
        }
    }

    private void recover(PaymentRefund stuckRefund) {
        try {
            paymentRefundService.recoverProcessingRefund(stuckRefund.getRefundId());
        } catch (RuntimeException exception) {
            log.error("멈춘 환불 복구에 실패했습니다. 다음 주기에 다시 시도합니다. refundId={}", stuckRefund.getRefundId(), exception);
        }
    }
}
