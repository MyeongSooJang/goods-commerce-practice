package com.goods.notification.domain.repository;

import com.goods.notification.domain.entity.Notification;
import com.goods.notification.domain.enumtype.NotificationType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface NotificationRepository {

    Notification save(Notification notification);

    /** 저장하고 바로 DB에 반영한다. */
    Notification saveAndFlush(Notification notification);

    Optional<Notification> findById(UUID notificationId);

    /** 회원의 알림을 최신순으로 조회한다. */
    Page<Notification> findAllByMemberId(UUID memberId, Pageable pageable);

    boolean existsByEventIdAndMemberIdAndType(UUID eventId, UUID memberId, NotificationType type);

    long countUnreadByMemberId(UUID memberId);
}
