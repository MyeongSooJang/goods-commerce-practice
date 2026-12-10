package com.goods.notification.application.service;

import com.goods.notification.application.dto.NotificationResult;
import com.goods.notification.application.monitoring.NotificationMetricsRecorder;
import com.goods.notification.application.port.NotificationPushPort;
import com.goods.notification.application.port.NotificationSubscriber;
import com.goods.notification.domain.entity.Notification;
import com.goods.notification.domain.enumtype.NotificationMetricReason;
import com.goods.notification.domain.enumtype.NotificationStatus;
import com.goods.notification.domain.repository.NotificationRepository;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationPushService {

    private final NotificationRepository notificationRepository;
    private final NotificationPushPort notificationPushPort;
    private final NotificationMetricsRecorder notificationMetricsRecorder;

    @Transactional
    public void push(NotificationResult notificationResult) {
        if (notificationResult == null) {
            return;
        }

        notificationMetricsRecorder.recordPushAttempt(notificationResult.type()); // 푸시 시도 계측

        Notification notification = notificationRepository.findById(notificationResult.notificationId())
                .orElseThrow(() -> new IllegalArgumentException(
                        "notification not found: " + notificationResult.notificationId()
                ));

        if (notification.hasStatus(NotificationStatus.PUSHED)) {
            notificationMetricsRecorder.recordPushSkippedAlreadyPushed(notificationResult.type()); // 이미 pushed no-op 계측
            log.debug(
                    "Push skipped because notification is already pushed. notificationId={} memberId={}",
                    notificationResult.notificationId(),
                    notificationResult.memberId()
            );
            return;
        }

        notificationPushPort.findSubscriber(notificationResult.memberId())
                .ifPresentOrElse(
                        subscriber -> sendAndMark(notificationResult, subscriber, notification),
                        () -> {
                            notificationMetricsRecorder.recordEmitterMissing(notificationResult.type()); // 푸시 실패 계측 - emitter 누락
                            log.debug(
                                    "No active SSE emitter found. notificationId={} memberId={}",
                                    notificationResult.notificationId(),
                                    notificationResult.memberId()
                            );
                        }
                );
    }

    private void sendAndMark(
            NotificationResult notificationResult,
            NotificationSubscriber subscriber,
            Notification notification
    ) {
        try {
            subscriber.send(notificationResult);
            markStatus(notification, NotificationStatus.PUSHED);
            notificationMetricsRecorder.recordPushSuccess(notificationResult.type()); // 푸시 성공 계측
        } catch (Exception e) {
            markStatus(notification, NotificationStatus.FAILED);
            notificationMetricsRecorder.recordPushFailure(
                    notificationResult.type(),
                    NotificationMetricReason.SEND_EXCEPTION.name()
            ); // 푸시 실패 계측 - 전송 예외
            subscriber.disconnect(e);

            log.warn(
                    "Failed to push SSE notification. notificationId={} memberId={}",
                    notificationResult.notificationId(),
                    notificationResult.memberId(),
                    e
            );
        }
    }

    private void markStatus(Notification notification, NotificationStatus status) {
        if (notification.hasStatus(status)) {
            return;
        }

        notification.changeStatus(status, LocalDateTime.now());
        notificationRepository.saveAndFlush(notification);
    }
}
