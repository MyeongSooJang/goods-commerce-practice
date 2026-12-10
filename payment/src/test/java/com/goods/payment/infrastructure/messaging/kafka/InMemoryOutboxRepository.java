package com.goods.payment.infrastructure.messaging.kafka;

import com.goods.payment.domain.entity.OutboxEvent;
import com.goods.payment.domain.enumtype.OutboxStatus;
import com.goods.payment.domain.repository.OutboxRepository;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** 상태를 엔티티가 아니라 이 저장소가 따로 관리하는 테스트용 outbox 저장소. 한 번에 최대 100건만 조회한다. */
class InMemoryOutboxRepository implements OutboxRepository {

    private static final int FIND_LIMIT = 100;

    private final Map<UUID, OutboxEvent> events = new LinkedHashMap<>();
    private final Map<UUID, OutboxStatus> statuses = new HashMap<>();
    private final Set<UUID> claimedElsewhere = new HashSet<>();

    void addPending(int count) {
        for (int i = 0; i < count; i++) {
            OutboxEvent event = OutboxEvent.create("topic", "TYPE", "aggregate-" + i, "trace-" + i, "{}");
            events.put(event.getId(), event);
            statuses.put(event.getId(), OutboxStatus.PENDING);
        }
    }

    /** 이미 다른 실행이 PROCESSING으로 선점한 것처럼 만든다. 조회에는 잡히지만 선점은 실패한다. */
    void markAsClaimedElsewhere(int count) {
        events.keySet().stream().limit(count).forEach(claimedElsewhere::add);
    }

    long countByStatus(OutboxStatus status) {
        return statuses.values().stream().filter(s -> s == status).count();
    }

    /** 재시도로 PENDING에 되돌아간 이벤트 수. */
    long countRetried() {
        return events.values().stream().filter(event -> event.getRetryCount() > 0).count();
    }

    /** 엔티티 메서드(revertToPending 등)로 바뀐 상태를 그대로 반영한다. */
    @Override
    public OutboxEvent save(OutboxEvent event) {
        events.put(event.getId(), event);
        statuses.put(event.getId(), event.getStatus());
        return event;
    }

    @Override
    public Optional<OutboxEvent> findById(UUID id) {
        return Optional.ofNullable(events.get(id));
    }

    @Override
    public List<OutboxEvent> findByStatus(OutboxStatus status) {
        return events.values().stream()
                .filter(event -> statuses.get(event.getId()) == status)
                .limit(FIND_LIMIT)
                .toList();
    }

    @Override
    public int changeToProcessingIfPending(UUID id) {
        if (claimedElsewhere.contains(id) || statuses.get(id) != OutboxStatus.PENDING) {
            return 0;
        }
        statuses.put(id, OutboxStatus.PROCESSING);
        return 1;
    }

    @Override
    public int changeToPublishedIfProcessing(UUID id) {
        if (statuses.get(id) != OutboxStatus.PROCESSING) {
            return 0;
        }
        statuses.put(id, OutboxStatus.PUBLISHED);
        return 1;
    }

    @Override
    public int revertStuckProcessingToPending(LocalDateTime threshold) {
        throw new UnsupportedOperationException();
    }
}
