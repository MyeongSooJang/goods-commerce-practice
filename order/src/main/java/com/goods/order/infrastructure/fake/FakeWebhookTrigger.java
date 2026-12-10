package com.goods.order.infrastructure.fake;

import com.goods.order.application.port.DeliveryCompletionPort;
import com.goods.order.application.service.DeliveryCompleteService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/**
 * {@link DeliveryCompletionPort}의 가짜 구현이다. 택배사 웹훅 대신 일정 시간 뒤 배송 완료로 바꾼다.
 * 프로필 구분 없이 등록되므로 운영 경로에서도 이 구현이 쓰인다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FakeWebhookTrigger implements DeliveryCompletionPort {

    private static final int DELIVERED_AFTER_SECONDS = 10;

    private final TaskScheduler taskScheduler;
    private final DeliveryCompleteService deliveryCompleteService;

    @Override
    public void scheduleDeliveryComplete(UUID deliveryId) {
        Instant triggerAt = Instant.now().plusSeconds(DELIVERED_AFTER_SECONDS);
        taskScheduler.schedule(
                () -> {
                    try {
                        deliveryCompleteService.complete(deliveryId);
                        log.info("가상 웹훅 발동 - 배송 완료 처리. deliveryId={}", deliveryId);
                    } catch (Exception e) {
                        log.error("가상 웹훅 처리 실패. deliveryId={}", deliveryId, e);
                    }
                },
                triggerAt
        );
        log.info("가상 웹훅 예약 완료. deliveryId={}, {}초 후 발동", deliveryId, DELIVERED_AFTER_SECONDS);
    }
}
