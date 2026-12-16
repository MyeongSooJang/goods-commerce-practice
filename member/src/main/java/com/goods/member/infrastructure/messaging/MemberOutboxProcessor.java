package com.goods.member.infrastructure.messaging;

import com.goods.member.domain.entity.OutboxEvent;
import com.goods.member.domain.enumtype.OutboxStatus;
import com.goods.member.domain.repository.OutboxRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class MemberOutboxProcessor {

    private final OutboxRepository outboxRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final TransactionTemplate newTransactionTemplate;

    public MemberOutboxProcessor(
            OutboxRepository outboxRepository,
            KafkaTemplate<String, String> kafkaTemplate,
            PlatformTransactionManager transactionManager
    ) {
        this.outboxRepository = outboxRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.newTransactionTemplate = new TransactionTemplate(transactionManager);
        this.newTransactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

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
        if (exception.getMessage() == null || exception.getMessage().isBlank()) {
            return "Kafka 발행 실패 원인을 확인할 수 없습니다.";
        }
        return exception.getMessage();
    }
}
