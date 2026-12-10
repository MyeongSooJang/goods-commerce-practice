package com.goods.payment.infrastructure.messaging.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.goods.payment.domain.enumtype.OutboxStatus;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

@DisplayName("PaymentOutboxProcessor 테스트")
class PaymentOutboxProcessorTest {

    private final InMemoryOutboxRepository outboxRepository = new InMemoryOutboxRepository();

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);

    private PaymentOutboxProcessor processor;

    @BeforeEach
    void setUp() {
        PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
        given(transactionManager.getTransaction(any())).willReturn(new SimpleTransactionStatus());
        CompletableFuture<SendResult<String, String>> sent = CompletableFuture.completedFuture(null);
        given(kafkaTemplate.send(anyString(), anyString(), anyString())).willReturn(sent);
        processor = new PaymentOutboxProcessor(outboxRepository, kafkaTemplate, transactionManager);
    }

    @Test
    @DisplayName("PENDING이 한 번에 조회하는 100건보다 많아도 한 번의 실행으로 모두 발행한다")
    void process_morePendingThanOneBatch_publishesAll() {
        outboxRepository.addPending(250);

        processor.process();

        verify(kafkaTemplate, times(250)).send(anyString(), anyString(), anyString());
        assertThat(outboxRepository.countByStatus(OutboxStatus.PENDING)).isZero();
        assertThat(outboxRepository.countByStatus(OutboxStatus.PUBLISHED)).isEqualTo(250);
    }

    @Test
    @DisplayName("PENDING이 없으면 아무것도 발행하지 않는다")
    void process_nothingPending_publishesNothing() {
        processor.process();

        verify(kafkaTemplate, never()).send(anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("다른 실행이 이미 선점한 이벤트는 발행하지 않고, 선점하지 못한 이벤트 때문에 무한히 돌지 않는다")
    void process_claimedElsewhere_isSkippedAndLoopEnds() {
        outboxRepository.addPending(5);
        outboxRepository.markAsClaimedElsewhere(5);

        processor.process();

        verify(kafkaTemplate, never()).send(anyString(), anyString(), anyString());
        assertThat(outboxRepository.countByStatus(OutboxStatus.PENDING)).isEqualTo(5);
    }

    @Test
    @DisplayName("전송이 실패하면 실패한 이벤트를 PENDING으로 되돌리고 이번 실행은 멈춘다")
    void process_sendFails_revertsToPendingAndStops() {
        outboxRepository.addPending(250);
        CompletableFuture<SendResult<String, String>> failed = CompletableFuture.failedFuture(new RuntimeException("broker down"));
        given(kafkaTemplate.send(anyString(), anyString(), anyString())).willReturn(failed);

        processor.process();

        verify(kafkaTemplate, times(100)).send(anyString(), anyString(), anyString());
        assertThat(outboxRepository.countByStatus(OutboxStatus.PENDING)).isEqualTo(250);
        assertThat(outboxRepository.countRetried()).isEqualTo(100);
    }
}
