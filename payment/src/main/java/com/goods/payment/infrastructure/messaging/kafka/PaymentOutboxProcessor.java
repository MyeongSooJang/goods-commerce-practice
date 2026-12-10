package com.goods.payment.infrastructure.messaging.kafka;

import com.goods.payment.domain.entity.OutboxEvent;
import com.goods.payment.domain.enumtype.OutboxStatus;
import com.goods.payment.domain.repository.OutboxRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * payment outbox의 PENDING 이벤트를 Kafka로 릴레이한다.
 * 묶음 단위로 "선점(PROCESSING) 커밋 → 전송 → 결과 대기 → 성공·실패 기록 커밋"을 반복한다.
 * 결과 기록을 producer 콜백 스레드가 아닌 이 스레드에서 하므로, 전송을 처리하는 producer I/O 스레드가 DB 작업으로 막히지 않는다.
 */
@Component
public class PaymentOutboxProcessor {

    private final OutboxRepository outboxRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final TransactionTemplate newTransactionTemplate;

    public PaymentOutboxProcessor(
            OutboxRepository outboxRepository,
            KafkaTemplate<String, String> kafkaTemplate,
            PlatformTransactionManager transactionManager
    ) {
        this.outboxRepository = outboxRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.newTransactionTemplate = new TransactionTemplate(transactionManager);
        // AFTER_COMMIT 단계에서 불려도 항상 독립된 새 트랜잭션에서 기록하고 커밋한다.
        this.newTransactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * PENDING 이벤트가 없어질 때까지 묶음 단위로 발행한다.
     * 한 묶음이라도 전송에 실패하면 이번 실행을 멈춘다. 실패한 이벤트를 곧바로 다시 잡아 재시도 횟수를 소진하지 않도록,
     * 재시도는 다음 트리거나 5초 폴링에 맡긴다.
     */
    public void process() {
        List<OutboxEvent> claimedEvents = claimPendingEvents();
        while (!claimedEvents.isEmpty() && publishAndRecord(claimedEvents)) {
            claimedEvents = claimPendingEvents();
        }
    }

    private List<OutboxEvent> claimPendingEvents() {
        return newTransactionTemplate.execute(status -> {
            List<OutboxEvent> claimedEvents = new ArrayList<>();
            for (OutboxEvent event : outboxRepository.findByStatus(OutboxStatus.PENDING)) {
                if (outboxRepository.changeToProcessingIfPending(event.getId()) > 0) {
                    claimedEvents.add(event);
                }
            }
            return claimedEvents;
        });
    }

    /** 묶음을 모두 전송하고 결과를 기다린 뒤 한 트랜잭션에서 기록한다. 전부 성공했으면 true. */
    private boolean publishAndRecord(List<OutboxEvent> events) {
        List<CompletableFuture<Throwable>> sendFailures = events.stream().map(this::sendToKafka).toList();
        CompletableFuture.allOf(sendFailures.toArray(CompletableFuture[]::new)).join();

        List<Throwable> failures = sendFailures.stream().map(CompletableFuture::join).toList();
        newTransactionTemplate.executeWithoutResult(status -> {
            for (int i = 0; i < events.size(); i++) {
                recordPublishResult(events.get(i), failures.get(i));
            }
        });
        return failures.stream().allMatch(failure -> failure == null);
    }

    /** 전송 결과를 실패 원인으로 바꾼다. 성공이면 null. */
    private CompletableFuture<Throwable> sendToKafka(OutboxEvent event) {
        try {
            return kafkaTemplate.send(event.getTopic(), event.getAggregateId(), event.getPayload())
                    .handle((result, exception) -> exception);
        } catch (RuntimeException e) {
            return CompletableFuture.completedFuture(e);
        }
    }

    private void recordPublishResult(OutboxEvent event, Throwable failure) {
        if (failure == null) {
            outboxRepository.changeToPublishedIfProcessing(event.getId());
            return;
        }
        outboxRepository.findById(event.getId()).ifPresent(outboxEvent -> {
            outboxEvent.revertToPending(resolveLastErrorMessage(failure));
            outboxRepository.save(outboxEvent);
        });
    }

    private String resolveLastErrorMessage(Throwable exception) {
        if (exception == null || exception.getMessage() == null || exception.getMessage().isBlank()) {
            return "Kafka 발행 실패 원인을 확인할 수 없습니다.";
        }
        return exception.getMessage();
    }
}
