package com.goods.payment.infrastructure.messaging.kafka;

import com.goods.payment.application.event.OutboxEventPendingTrigger;
import jakarta.annotation.PreDestroy;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * payment outbox 릴레이 스케줄러다.
 * 커밋 직후 트리거와 5초 폴링이 모두 전용 단일 스레드에 릴레이를 요청한다.
 * 릴레이는 한 번에 하나만 돌고, 실행 중에 들어온 요청은 하나로 합쳐 다음 실행에 반영된다.
 * 커밋 트리거를 받는 컨슈머 스레드에서 릴레이를 직접 돌리지 않아 컨슈머가 오래 막히지 않는다.
 */
@Slf4j
@Component
public class PaymentOutboxPublisher {

    private final PaymentOutboxProcessor paymentOutboxProcessor;
    private final AtomicBoolean relayRequested = new AtomicBoolean(false);
    private final ExecutorService relayExecutor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "payment-outbox-relay");
        thread.setDaemon(true);
        return thread;
    });

    public PaymentOutboxPublisher(PaymentOutboxProcessor paymentOutboxProcessor) {
        this.paymentOutboxProcessor = paymentOutboxProcessor;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOutboxEventCreated(OutboxEventPendingTrigger trigger) {
        requestRelay();
    }

    @Scheduled(fixedDelay = 5000)
    public void scheduledRelay() {
        requestRelay();
    }

    private void requestRelay() {
        if (relayRequested.compareAndSet(false, true)) {
            relayExecutor.execute(this::relay);
        }
    }

    private void relay() {
        relayRequested.set(false);
        try {
            paymentOutboxProcessor.process();
        } catch (RuntimeException e) {
            log.error("payment outbox 릴레이 실패 — 다음 요청에서 다시 시도한다.", e);
        }
    }

    @PreDestroy
    void shutdown() {
        relayExecutor.shutdown();
    }
}
