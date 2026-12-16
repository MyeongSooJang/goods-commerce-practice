package com.goods.member.infrastructure.messaging;

import com.goods.member.application.port.MemberEventPort;
import com.goods.member.application.event.AccountVerificationExpiredEvent;
import com.goods.member.application.event.AccountVerificationFailedEvent;
import com.goods.member.application.event.MemberOauthLinkedEvent;
import com.goods.member.application.event.MemberSignedUpEvent;
import com.goods.member.application.event.SellerPromotedEvent;
import com.goods.common.event.contract.EventEnvelope;
import com.goods.member.domain.entity.Member;
import com.goods.member.domain.entity.OutboxEvent;
import com.goods.member.domain.entity.Seller;
import com.goods.member.domain.repository.OutboxRepository;
import com.goods.member.infrastructure.messaging.kafka.KafkaTopics;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class SpringMemberEventPublisher implements MemberEventPort {

    private static final String MEMBER_SIGNED_UP_EVENT_TYPE = "MEMBER_SIGNED_UP";
    private static final String SOURCE = "member-service";
    private static final String MOCK_TRACE_ID = "mock-trace-id";

    private final ApplicationEventPublisher applicationEventPublisher;
    private final OutboxRepository outboxRepository;
    private final ObjectMapper objectMapper;

    @Override
    public void publishMemberSignedUp(Member member) {
        MemberSignedUpEvent event = new MemberSignedUpEvent(member.getMemberId(), member.getEmail());
        UUID eventId = UUID.randomUUID();
        EventEnvelope<MemberSignedUpEvent> envelope = new EventEnvelope<>(
                eventId,
                MEMBER_SIGNED_UP_EVENT_TYPE,
                SOURCE,
                event.memberId(),
                event.memberId(),
                Instant.now(),
                MOCK_TRACE_ID,
                event
        );
        outboxRepository.save(OutboxEvent.create(
                eventId,
                KafkaTopics.MEMBER_SIGNED_UP,
                MEMBER_SIGNED_UP_EVENT_TYPE,
                event.memberId().toString(),
                MOCK_TRACE_ID,
                objectMapper.writeValueAsString(envelope),
                LocalDateTime.now()
        ));
        applicationEventPublisher.publishEvent(event);
    }

    @Override
    public void publishSellerPromoted(Member member, Seller seller) {
        applicationEventPublisher.publishEvent(new SellerPromotedEvent(
                member.getMemberId(),
                seller.getSellerId(),
                seller.getBankName()
        ));
    }

    @Override
    public void publishAccountVerificationExpired(UUID memberId, String sessionId, String reason) {
        applicationEventPublisher.publishEvent(new AccountVerificationExpiredEvent(
                memberId,
                sessionId,
                reason
        ));
    }

    @Override
    public void publishAccountVerificationFailed(UUID memberId, String sessionId, String reason) {
        applicationEventPublisher.publishEvent(new AccountVerificationFailedEvent(
                memberId,
                sessionId,
                reason
        ));
    }

    @Override
    public void publishMemberOauthLinked(
            UUID memberId,
            String provider,
            String providerUserId,
            String providerEmail,
            String providerNickname,
            LocalDateTime linkedAt
    ) {
        applicationEventPublisher.publishEvent(new MemberOauthLinkedEvent(
                memberId,
                provider,
                providerUserId,
                providerEmail,
                providerNickname,
                linkedAt
        ));
    }
}
