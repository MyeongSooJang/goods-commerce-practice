package com.goods.member.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.goods.member.domain.entity.OutboxEvent;
import com.goods.member.domain.enumtype.OutboxStatus;
import com.goods.member.domain.repository.OutboxRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.transaction.PlatformTransactionManager;

@ExtendWith(MockitoExtension.class)
class MemberOutboxProcessorTest {

    @Mock
    private OutboxRepository outboxRepository;

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    @Mock
    private PlatformTransactionManager transactionManager;

    private MemberOutboxProcessor processor;

    @BeforeEach
    void setUp() {
        processor = new MemberOutboxProcessor(outboxRepository, kafkaTemplate, transactionManager);
    }

    private OutboxEvent pendingEvent() {
        return OutboxEvent.create(
                UUID.randomUUID(),
                "member-signed-up",
                "MEMBER_SIGNED_UP",
                UUID.randomUUID().toString(),
                "trace-id",
                "{\"ok\":true}",
                LocalDateTime.of(2024, 1, 1, 12, 0, 0)
        );
    }

    @Test
    void 전송에_성공하면_발행_완료로_기록한다() {
        OutboxEvent event = pendingEvent();
        given(outboxRepository.findByStatus(OutboxStatus.PENDING)).willReturn(List.of(event)).willReturn(List.of());
        given(outboxRepository.changeToProcessingIfPending(event.getId())).willReturn(1);
        given(kafkaTemplate.send(event.getTopic(), event.getAggregateId(), event.getPayload()))
                .willReturn(CompletableFuture.completedFuture((SendResult<String, String>) null));

        processor.process();

        verify(outboxRepository).changeToPublishedIfProcessing(event.getId());
        verify(outboxRepository, never()).save(any(OutboxEvent.class));
    }

    @Test
    void 전송에_실패하면_대기_상태로_되돌리고_사유를_기록한다() {
        OutboxEvent event = pendingEvent();
        given(outboxRepository.findByStatus(OutboxStatus.PENDING)).willReturn(List.of(event));
        given(outboxRepository.changeToProcessingIfPending(event.getId())).willReturn(1);
        given(kafkaTemplate.send(anyString(), anyString(), anyString()))
                .willReturn(CompletableFuture.failedFuture(new IllegalStateException("broker unavailable")));
        given(outboxRepository.findById(event.getId())).willReturn(Optional.of(event));

        processor.process();

        assertThat(event.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(event.getRetryCount()).isEqualTo(1);
        assertThat(event.getLastErrorMessage()).contains("broker unavailable");
        verify(outboxRepository, never()).changeToPublishedIfProcessing(event.getId());
    }

    @Test
    void 다른_인스턴스가_먼저_선점한_이벤트는_전송하지_않는다() {
        OutboxEvent event = pendingEvent();
        given(outboxRepository.findByStatus(OutboxStatus.PENDING)).willReturn(List.of(event));
        given(outboxRepository.changeToProcessingIfPending(event.getId())).willReturn(0);

        processor.process();

        verify(kafkaTemplate, never()).send(anyString(), anyString(), anyString());
    }
}
