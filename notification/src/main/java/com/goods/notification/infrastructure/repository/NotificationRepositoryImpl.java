package com.goods.notification.infrastructure.repository;

import com.goods.notification.domain.entity.Notification;
import com.goods.notification.domain.enumtype.NotificationType;
import com.goods.notification.domain.repository.NotificationRepository;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class NotificationRepositoryImpl implements NotificationRepository {

    private final NotificationJpaRepository jpaRepository;

    @Override
    public Notification save(Notification notification) {
        return jpaRepository.save(notification);
    }

    @Override
    public Notification saveAndFlush(Notification notification) {
        return jpaRepository.saveAndFlush(notification);
    }

    @Override
    public Optional<Notification> findById(UUID notificationId) {
        return jpaRepository.findById(notificationId);
    }

    @Override
    public Page<Notification> findAllByMemberId(UUID memberId, Pageable pageable) {
        return jpaRepository.findAllByMemberIdOrderByCreatedAtDesc(memberId, pageable);
    }

    @Override
    public boolean existsByEventIdAndMemberIdAndType(UUID eventId, UUID memberId, NotificationType type) {
        return jpaRepository.existsByEventIdAndMemberIdAndType(eventId, memberId, type);
    }

    @Override
    public long countUnreadByMemberId(UUID memberId) {
        return jpaRepository.countByMemberIdAndReadFalse(memberId);
    }
}
