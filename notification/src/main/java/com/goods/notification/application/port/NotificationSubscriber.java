package com.goods.notification.application.port;

import com.goods.notification.application.dto.NotificationResult;
import java.io.IOException;

/** {@link NotificationPushPort}가 찾아 준, 알림을 받을 회원 한 명의 연결이다. */
public interface NotificationSubscriber {

    /** 알림 한 건을 보낸다. 보내지 못하면 예외를 던진다. */
    void send(NotificationResult notification) throws IOException;

    /** 전송 실패 후 이 연결을 끊고 더 이상 찾지 못하게 한다. 그 사이 새로 맺은 연결은 건드리지 않는다. */
    void disconnect(Exception cause);
}
