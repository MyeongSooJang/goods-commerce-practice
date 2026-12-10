package com.goods.payment.infrastructure.messaging.kafka;

import com.goods.payment.application.dto.CreateWalletCommand;
import com.goods.payment.application.service.WalletCreationService;
import com.goods.payment.common.exception.InvalidChargeRequestException;
import com.goods.payment.infrastructure.messaging.kafka.contract.MemberSignedUpPayload;
import com.goods.common.event.contract.EventEnvelope;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
public class MemberCreatedEventConsumer {

    private static final String MEMBER_SIGNED_UP_EVENT_TYPE = "MEMBER_SIGNED_UP";
    private static final ZoneId KOREA_ZONE_ID = ZoneId.of("Asia/Seoul");
    private static final TypeReference<EventEnvelope<MemberSignedUpPayload>> MEMBER_SIGNED_UP_ENVELOPE_TYPE =
            new TypeReference<>() {
            };

    private final WalletCreationService walletCreationService;
    private final ObjectMapper objectMapper;

    public MemberCreatedEventConsumer(WalletCreationService walletCreationService, ObjectMapper objectMapper) {
        this.walletCreationService = walletCreationService;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(
            topics = KafkaTopics.MEMBER_CREATED,
            groupId = KafkaConsumerGroups.PAYMENT_SERVICE,
            containerFactory = "memberCreatedKafkaListenerContainerFactory"
    )
    public void listen(String eventJson) {
        try {
            EventEnvelope<MemberSignedUpPayload> event = objectMapper.readValue(
                    eventJson,
                    MEMBER_SIGNED_UP_ENVELOPE_TYPE
            );
            validateEvent(event);

            MemberSignedUpPayload payload = event.payload();
            walletCreationService.createWallet(new CreateWalletCommand(
                    payload.memberId(),
                    toKoreaLocalDateTime(event.occurredAt())
            ));
        } catch (Exception e) {
            log.error("회원 가입 이벤트 엔벌로프 처리에 실패했습니다.", e);
            throw new RuntimeException("회원 가입 이벤트 엔벌로프 처리에 실패했습니다.", e);
        }
    }

    private void validateEvent(EventEnvelope<MemberSignedUpPayload> event) {
        if (event == null) {
            throw new InvalidChargeRequestException("회원 가입 이벤트는 필수입니다.");
        }
        if (event.eventId() == null) {
            throw new InvalidChargeRequestException("eventId는 필수입니다.");
        }
        if (!MEMBER_SIGNED_UP_EVENT_TYPE.equals(event.eventType())) {
            throw new InvalidChargeRequestException("지원하지 않는 eventType입니다. eventType=" + event.eventType());
        }
        if (event.source() == null || event.source().isBlank()) {
            throw new InvalidChargeRequestException("source는 필수입니다.");
        }
        if (event.recipientId() == null) {
            throw new InvalidChargeRequestException("recipientId는 필수입니다.");
        }
        if (event.payload() == null) {
            throw new InvalidChargeRequestException("payload는 필수입니다.");
        }
        if (event.payload().memberId() == null) {
            throw new InvalidChargeRequestException("payload.memberId는 필수입니다.");
        }
        if (event.payload().email() == null || event.payload().email().isBlank()) {
            throw new InvalidChargeRequestException("payload.email은 필수입니다.");
        }
        if (event.occurredAt() == null) {
            throw new InvalidChargeRequestException("occurredAt은 필수입니다.");
        }
        if (!Objects.equals(event.recipientId(), event.payload().memberId())) {
            throw new InvalidChargeRequestException("recipientId와 payload.memberId는 일치해야 합니다.");
        }
    }

    private LocalDateTime toKoreaLocalDateTime(java.time.Instant instant) {
        return LocalDateTime.ofInstant(instant, KOREA_ZONE_ID);
    }
}
