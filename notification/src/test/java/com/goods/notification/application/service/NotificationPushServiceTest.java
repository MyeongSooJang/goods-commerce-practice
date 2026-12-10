package com.goods.notification.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.goods.notification.application.dto.NotificationResult;
import com.goods.notification.application.monitoring.NotificationMetricsRecorder;
import com.goods.notification.application.port.NotificationPushPort;
import com.goods.notification.application.port.NotificationSubscriber;
import com.goods.notification.domain.entity.Notification;
import com.goods.notification.domain.enumtype.NotificationStatus;
import com.goods.notification.domain.enumtype.NotificationType;
import com.goods.notification.domain.repository.NotificationRepository;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationPushServiceTest {

    @Mock
    private NotificationRepository notificationRepository;

    @Mock
    private NotificationPushPort notificationPushPort;

    @Mock
    private NotificationSubscriber subscriber;

    @Mock
    private NotificationMetricsRecorder notificationMetricsRecorder;

    private NotificationPushService notificationPushService;

    @BeforeEach
    void setUp() {
        notificationPushService = new NotificationPushService(
                notificationRepository,
                notificationPushPort,
                notificationMetricsRecorder
        );
    }

    private Notification notificationIn(NotificationStatus status) {
        return Notification.create(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "trace-id",
                UUID.randomUUID(),
                NotificationType.BUYER_SIGNUP_COMPLETED,
                "Welcome",
                "Hello",
                null,
                null,
                status,
                LocalDateTime.of(2026, 4, 16, 10, 0, 0)
        );
    }

    @Test
    void 접속_중인_회원에게_보내면_알림이_PUSHED_상태가_된다() throws Exception {
        // given
        Notification notification = notificationIn(NotificationStatus.STORED);
        NotificationResult result = NotificationResult.from(notification);
        when(notificationRepository.findById(notification.getNotificationId())).thenReturn(Optional.of(notification));
        when(notificationPushPort.findSubscriber(notification.getMemberId())).thenReturn(Optional.of(subscriber));

        // when
        notificationPushService.push(result);

        // then
        verify(subscriber).send(result);
        verify(notificationMetricsRecorder).recordPushSuccess(NotificationType.BUYER_SIGNUP_COMPLETED);
        assertThat(notification.getStatus()).isEqualTo(NotificationStatus.PUSHED);
    }

    @Test
    void 접속하지_않은_회원의_알림은_STORED_상태로_남는다() {
        // given
        Notification notification = notificationIn(NotificationStatus.STORED);
        when(notificationRepository.findById(notification.getNotificationId())).thenReturn(Optional.of(notification));
        when(notificationPushPort.findSubscriber(notification.getMemberId())).thenReturn(Optional.empty());

        // when
        notificationPushService.push(NotificationResult.from(notification));

        // then
        verify(notificationMetricsRecorder).recordEmitterMissing(NotificationType.BUYER_SIGNUP_COMPLETED);
        assertThat(notification.getStatus()).isEqualTo(NotificationStatus.STORED);
    }

    @Test
    void 전송에_실패하면_알림이_FAILED_상태가_되고_연결을_끊는다() throws Exception {
        // given
        Notification notification = notificationIn(NotificationStatus.STORED);
        NotificationResult result = NotificationResult.from(notification);
        IOException sendFailure = new IOException("broken pipe");
        when(notificationRepository.findById(notification.getNotificationId())).thenReturn(Optional.of(notification));
        when(notificationPushPort.findSubscriber(notification.getMemberId())).thenReturn(Optional.of(subscriber));
        doThrow(sendFailure).when(subscriber).send(result);

        // when
        notificationPushService.push(result);

        // then
        assertThat(notification.getStatus()).isEqualTo(NotificationStatus.FAILED);
        verify(subscriber).disconnect(sendFailure);
    }

    @Test
    void 이미_PUSHED인_알림은_다시_보내지_않는다() {
        // given
        Notification notification = notificationIn(NotificationStatus.PUSHED);
        when(notificationRepository.findById(notification.getNotificationId())).thenReturn(Optional.of(notification));

        // when
        notificationPushService.push(NotificationResult.from(notification));

        // then
        verify(notificationMetricsRecorder).recordPushSkippedAlreadyPushed(NotificationType.BUYER_SIGNUP_COMPLETED);
        verify(notificationPushPort, never()).findSubscriber(any());
        verify(notificationRepository, never()).saveAndFlush(any());
        assertThat(notification.getStatus()).isEqualTo(NotificationStatus.PUSHED);
    }
}
