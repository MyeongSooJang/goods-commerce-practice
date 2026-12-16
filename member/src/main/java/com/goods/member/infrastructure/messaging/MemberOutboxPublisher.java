package com.goods.member.infrastructure.messaging;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class MemberOutboxPublisher {

    private final MemberOutboxProcessor memberOutboxProcessor;
    private final AtomicBoolean relayRequested = new AtomicBoolean(false);
    private final ExecutorService relayExecutor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "member-outbox-relay");
        thread.setDaemon(true);
        return thread;
    });

    public MemberOutboxPublisher(MemberOutboxProcessor memberOutboxProcessor) {
        this.memberOutboxProcessor = memberOutboxProcessor;
    }

    @Scheduled(fixedDelay = 5000)
    public void relayPeriodically() {
        requestRelay();
    }

    public void requestRelay() {
        if (relayRequested.compareAndSet(false, true)) {
            relayExecutor.execute(this::relay);
        }
    }

    private void relay() {
        relayRequested.set(false);
        try {
            memberOutboxProcessor.process();
        } catch (RuntimeException e) {
            log.error("member outbox 릴레이 실패 — 다음 요청에서 다시 시도한다.", e);
        }
    }

    @PreDestroy
    void shutdown() {
        relayExecutor.shutdown();
    }
}
