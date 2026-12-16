package com.goods.member.infrastructure.messaging;

import com.goods.member.domain.repository.OutboxRepository;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class MemberOutboxRecoveryJob {

    private static final long STUCK_AFTER_MINUTES = 5;

    private final OutboxRepository outboxRepository;

    @Scheduled(fixedDelay = 60000)
    @Transactional
    public void recoverStuckProcessing() {
        outboxRepository.revertStuckProcessingToPending(LocalDateTime.now().minusMinutes(STUCK_AFTER_MINUTES));
    }
}
