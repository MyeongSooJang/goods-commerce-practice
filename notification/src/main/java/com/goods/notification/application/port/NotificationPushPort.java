package com.goods.notification.application.port;

import java.util.Optional;
import java.util.UUID;

/**
 * 접속 중인 회원에게 알림을 실시간으로 보내는 통로다.
 * 연결 방식(SSE 등)과 연결 보관은 구현체가 정한다.
 */
public interface NotificationPushPort {

    /** 회원이 지금 알림을 받을 수 있게 연결되어 있으면 그 연결을 돌려준다. */
    Optional<NotificationSubscriber> findSubscriber(UUID memberId);
}
