package com.goods.member.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.goods.member.domain.enumtype.OutboxStatus;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OutboxEventTest {

    private OutboxEvent pendingEvent() {
        return OutboxEvent.create(
                UUID.randomUUID(),
                "member-signed-up",
                "MEMBER_SIGNED_UP",
                UUID.randomUUID().toString(),
                "trace-id",
                "{}",
                LocalDateTime.of(2024, 1, 1, 12, 0, 0)
        );
    }

    @Test
    void 새로_만든_이벤트는_발행_대기_상태이다() {
        OutboxEvent event = pendingEvent();

        assertThat(event.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(event.getRetryCount()).isZero();
    }

    @Test
    void 발행에_실패하면_재시도_횟수와_사유를_기록하고_대기_상태로_돌아간다() {
        OutboxEvent event = pendingEvent();

        event.revertToPending("broker unavailable");

        assertThat(event.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(event.getRetryCount()).isEqualTo(1);
        assertThat(event.getLastErrorMessage()).isEqualTo("broker unavailable");
    }

    @Test
    void 재시도_횟수가_한도에_도달하면_실패_상태가_된다() {
        OutboxEvent event = pendingEvent();

        for (int attempt = 0; attempt < 5; attempt++) {
            event.revertToPending("broker unavailable");
        }

        assertThat(event.getStatus()).isEqualTo(OutboxStatus.FAILED);
    }
}
