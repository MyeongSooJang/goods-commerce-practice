package com.goods.member.infrastructure.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import com.goods.common.security.auth.enumtype.MemberRole;
import com.goods.member.application.event.MemberSignedUpEvent;
import com.goods.member.domain.entity.Member;
import com.goods.member.domain.entity.OutboxEvent;
import com.goods.member.domain.enumtype.MemberStatus;
import com.goods.member.domain.enumtype.OutboxStatus;
import com.goods.member.domain.repository.OutboxRepository;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class SpringMemberEventPublisherTest {

    @Mock
    private ApplicationEventPublisher applicationEventPublisher;

    @Mock
    private OutboxRepository outboxRepository;

    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    private Member member(UUID memberId) {
        LocalDateTime now = LocalDateTime.of(2024, 1, 1, 12, 0, 0);
        return Member.create(
                memberId,
                "member@test.com",
                "password",
                "nickname",
                null,
                null,
                null,
                MemberRole.USER,
                MemberStatus.ACTIVE,
                now,
                now
        );
    }

    @Test
    void 가입_이벤트를_발행하면_계약_메시지를_발행_대기_outbox로_저장한다() {
        SpringMemberEventPublisher publisher =
                new SpringMemberEventPublisher(applicationEventPublisher, outboxRepository, objectMapper);
        UUID memberId = UUID.randomUUID();

        publisher.publishMemberSignedUp(member(memberId));

        ArgumentCaptor<OutboxEvent> captor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxRepository).save(captor.capture());
        OutboxEvent saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(saved.getTopic()).isEqualTo("member-signed-up");
        assertThat(saved.getEventType()).isEqualTo("MEMBER_SIGNED_UP");
        assertThat(saved.getAggregateId()).isEqualTo(memberId.toString());

        JsonNode envelope = objectMapper.readTree(saved.getPayload());
        assertThat(envelope.get("eventId").asString()).isEqualTo(saved.getId().toString());
        assertThat(envelope.get("eventType").asString()).isEqualTo("MEMBER_SIGNED_UP");
        assertThat(envelope.get("recipientId").asString()).isEqualTo(memberId.toString());
        assertThat(envelope.get("payload").get("memberId").asString()).isEqualTo(memberId.toString());
    }

    @Test
    void 가입_이벤트를_발행하면_커밋_후_릴레이를_깨우는_스프링_이벤트도_발행한다() {
        SpringMemberEventPublisher publisher =
                new SpringMemberEventPublisher(applicationEventPublisher, outboxRepository, objectMapper);
        UUID memberId = UUID.randomUUID();

        publisher.publishMemberSignedUp(member(memberId));

        verify(applicationEventPublisher).publishEvent(new MemberSignedUpEvent(memberId, "member@test.com"));
    }
}
