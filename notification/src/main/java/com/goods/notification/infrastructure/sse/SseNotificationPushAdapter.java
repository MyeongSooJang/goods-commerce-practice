package com.goods.notification.infrastructure.sse;

import com.goods.notification.application.dto.NotificationResult;
import com.goods.notification.application.port.NotificationPushPort;
import com.goods.notification.application.port.NotificationSubscriber;
import java.io.IOException;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Component
@RequiredArgsConstructor
public class SseNotificationPushAdapter implements NotificationPushPort {

    private static final String SSE_EVENT_NAME = "notification";

    private final NotificationSseEmitterRegistry emitterRegistry;

    @Override
    public Optional<NotificationSubscriber> findSubscriber(UUID memberId) {
        return emitterRegistry.find(memberId)
                .map(emitter -> new SseNotificationSubscriber(memberId, emitter));
    }

    private class SseNotificationSubscriber implements NotificationSubscriber {

        private final UUID memberId;
        private final SseEmitter emitter;

        private SseNotificationSubscriber(UUID memberId, SseEmitter emitter) {
            this.memberId = memberId;
            this.emitter = emitter;
        }

        @Override
        public void send(NotificationResult notification) throws IOException {
            emitter.send(SseEmitter.event()
                    .name(SSE_EVENT_NAME)
                    .data(notification));
        }

        @Override
        public void disconnect(Exception cause) {
            emitterRegistry.remove(memberId, emitter);
            emitter.completeWithError(cause);
        }
    }
}
