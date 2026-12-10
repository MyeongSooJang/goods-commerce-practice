package com.goods.payment.infrastructure.messaging.kafka;

import com.goods.payment.application.dto.AuctionDepositCommand;
import com.goods.payment.application.dto.AuctionDepositResult;
import com.goods.payment.application.service.AuctionDepositBatchService;
import com.goods.payment.application.service.AuctionDepositService;
import com.goods.payment.common.exception.AuctionBidFeeEventValidationException;
import com.goods.payment.common.exception.CustomException;
import com.goods.payment.common.exception.ErrorCode;
import com.goods.payment.domain.model.AuctionDepositLedger.BidFeeOutcome;
import com.goods.payment.domain.service.IdentifierGenerator;
import com.goods.payment.domain.service.TimeProvider;
import com.goods.payment.infrastructure.messaging.kafka.contract.BidFeeChargeFailedMessage;
import com.goods.payment.infrastructure.messaging.kafka.contract.BidFeeChargeRequestMessage;
import com.goods.payment.infrastructure.messaging.kafka.contract.BidFeeChargeSucceededMessage;
import com.goods.common.event.contract.EventEnvelope;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.listener.BatchListenerFailedException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * auction -> payment 경매 입찰 보증금 처리 요청 이벤트를 소비한다.
 */
@Slf4j
@Component
public class AuctionBidFeeChargeRequestedEventConsumer {

    private static final ZoneId KOREA_ZONE_ID = ZoneId.of("Asia/Seoul");
    private static final String BID_FEE_CHARGE_REQUESTED_EVENT_TYPE = "BID_FEE_CHARGE_REQUESTED";
    private static final String BID_FEE_CHARGE_SUCCEEDED_EVENT_TYPE = "BID_FEE_CHARGE_SUCCEEDED";
    private static final String BID_FEE_CHARGE_FAILED_EVENT_TYPE = "BID_FEE_CHARGE_FAILED";
    private static final int MAX_HELD_CONFLICT_RETRY = 3;
    private static final TypeReference<EventEnvelope<BidFeeChargeRequestMessage>> BID_FEE_CHARGE_REQUESTED_ENVELOPE_TYPE =
            new TypeReference<>() {
            };

    private final AuctionDepositService auctionDepositService;
    private final AuctionDepositBatchService auctionDepositBatchService;
    private final TransactionTemplate transactionTemplate;
    private final AuctionBidFeeChargeResultOutboxEventSaver resultOutboxEventSaver;
    private final ObjectMapper objectMapper;
    private final IdentifierGenerator identifierGenerator;
    private final TimeProvider timeProvider;

    public AuctionBidFeeChargeRequestedEventConsumer(
            AuctionDepositService auctionDepositService,
            AuctionDepositBatchService auctionDepositBatchService,
            TransactionTemplate transactionTemplate,
            AuctionBidFeeChargeResultOutboxEventSaver resultOutboxEventSaver,
            ObjectMapper objectMapper,
            IdentifierGenerator identifierGenerator,
            TimeProvider timeProvider
    ) {
        this.auctionDepositService = auctionDepositService;
        this.auctionDepositBatchService = auctionDepositBatchService;
        this.transactionTemplate = transactionTemplate;
        this.resultOutboxEventSaver = resultOutboxEventSaver;
        this.objectMapper = objectMapper;
        this.identifierGenerator = identifierGenerator;
        this.timeProvider = timeProvider;
    }

    @KafkaListener(
            topics = KafkaTopics.AUCTION_BID_FEE_CHARGE_REQUESTED,
            groupId = KafkaConsumerGroups.PAYMENT_SERVICE,
            containerFactory = "auctionBidFeeChargeRequestedKafkaListenerContainerFactory"
    )
    public void listen(List<ConsumerRecord<String, String>> records) {
        List<PendingRequest> pending = new ArrayList<>();
        for (int index = 0; index < records.size(); index++) {
            ConsumerRecord<String, String> record = records.get(index);
            try {
                pending.add(new PendingRequest(index, parseAndValidate(record)));
            } catch (AuctionBidFeeEventValidationException e) {
                log.error("경매 입찰 보증금 처리 요청 검증 실패: topic={}, partition={}, offset={}, key={}, payloadSnippet={}",
                        record.topic(), record.partition(), record.offset(), record.key(),
                        summarizePayload(record.value()), e);
                // 검증에 실패한 레코드 앞의 유효한 요청을 먼저 처리해야, 프레임워크가 그 앞까지 오프셋을 확정한다.
                processBatchOrSingly(pending);
                throw new BatchListenerFailedException("경매 입찰 보증금 요청 검증 실패", e, index);
            }
        }
        processBatchOrSingly(pending);
    }

    private record PendingRequest(int recordIndex, BidFeeChargeRequestMessage event) {
    }

    private BidFeeChargeRequestMessage parseAndValidate(ConsumerRecord<String, String> record) {
        log.debug("경매 입찰 보증금 처리 요청 이벤트 수신: topic={}, partition={}, offset={}, key={}",
                record.topic(), record.partition(), record.offset(), record.key());
        EventEnvelope<BidFeeChargeRequestMessage> envelope = readEnvelope(record.value(), record);
        validateEnvelope(envelope, record);
        BidFeeChargeRequestMessage event = envelope.payload();
        validateEvent(event);
        return event;
    }

    /** 묶음 한 번으로 처리하고, 기술적 오류가 나면 건별 경로로 한 건씩 다시 처리한다. */
    private void processBatchOrSingly(List<PendingRequest> pending) {
        if (pending.isEmpty()) {
            return;
        }
        try {
            processAsBatch(pending);
        } catch (RuntimeException e) {
            log.warn("경매 입찰 보증금 묶음 처리 실패 — 건별 처리로 전환: size={}", pending.size(), e);
            processSingly(pending);
        }
        pending.clear();
    }

    /** 보증금 처리와 결과 outbox 저장을 한 트랜잭션으로 묶는다. */
    private void processAsBatch(List<PendingRequest> pending) {
        List<AuctionDepositCommand> commands = pending.stream().map(request -> toCommand(request.event())).toList();
        transactionTemplate.executeWithoutResult(status -> {
            List<BidFeeOutcome> outcomes = auctionDepositBatchService.processBatch(commands);
            saveOutcomes(pending, outcomes);
        });
    }

    private void saveOutcomes(List<PendingRequest> pending, List<BidFeeOutcome> outcomes) {
        List<BidFeeChargeSucceededMessage> succeeded = new ArrayList<>();
        List<BidFeeChargeFailedMessage> failed = new ArrayList<>();
        for (int i = 0; i < pending.size(); i++) {
            BidFeeOutcome outcome = outcomes.get(i);
            if (outcome.isSucceeded()) {
                succeeded.add(succeededMessage(outcome.bidId(), outcome.auctionId()));
            } else {
                failed.add(failedMessage(pending.get(i).event(),
                        outcome.failure().getErrorCode().name(), outcome.failure().getMessage()));
            }
        }
        resultOutboxEventSaver.saveAll(BID_FEE_CHARGE_SUCCEEDED_EVENT_TYPE, succeeded,
                BID_FEE_CHARGE_FAILED_EVENT_TYPE, failed);
    }

    private void processSingly(List<PendingRequest> pending) {
        for (PendingRequest request : pending) {
            try {
                processSingle(request.event());
            } catch (RuntimeException e) {
                throw new BatchListenerFailedException("경매 입찰 보증금 건별 처리 실패", e, request.recordIndex());
            }
        }
    }

    private void processSingle(BidFeeChargeRequestMessage event) {
        try {
            AuctionDepositResult result = processWithHeldConflictRetry(toCommand(event));
            publishSuccess(result);
        } catch (CustomException e) {
            log.warn("경매 입찰 보증금 처리 비즈니스 실패 auctionId={} errorCode={}",
                    event.auctionId(), e.getErrorCode().name(), e);
            publishFailure(event, e.getErrorCode().name(), e.getMessage());
        }
    }

    private EventEnvelope<BidFeeChargeRequestMessage> readEnvelope(String eventJson, ConsumerRecord<String, String> record) {
        try {
            return objectMapper.readValue(eventJson, BID_FEE_CHARGE_REQUESTED_ENVELOPE_TYPE);
        } catch (Exception e) {
            log.error("경매 입찰 보증금 처리 요청 이벤트 역직렬화 실패: topic={}, partition={}, offset={}, key={}, payloadSnippet={}",
                    record.topic(), record.partition(), record.offset(), record.key(), summarizePayload(eventJson), e);
            throw new AuctionBidFeeEventValidationException(
                    ErrorCode.AUCTION_BID_FEE_EVENT_REQUIRED,
                    "경매 입찰 보증금 처리 요청 이벤트 역직렬화에 실패했습니다."
            );
        }
    }

    private void validateEnvelope(EventEnvelope<BidFeeChargeRequestMessage> envelope, ConsumerRecord<String, String> record) {
        if (envelope == null) {
            log.warn("경매 입찰 보증금 처리 요청 envelope 누락: topic={}, partition={}, offset={}",
                    record.topic(), record.partition(), record.offset());
            throw new AuctionBidFeeEventValidationException(ErrorCode.AUCTION_BID_FEE_EVENT_REQUIRED);
        }
        if (envelope.eventId() == null) {
            log.warn("경매 입찰 보증금 처리 요청 eventId 누락: topic={}, partition={}, offset={}",
                    record.topic(), record.partition(), record.offset());
            throw new AuctionBidFeeEventValidationException(ErrorCode.AUCTION_BID_FEE_EVENT_REQUIRED);
        }
        if (!BID_FEE_CHARGE_REQUESTED_EVENT_TYPE.equals(envelope.eventType())) {
            log.warn("경매 입찰 보증금 처리 요청 eventType 불일치: topic={}, partition={}, offset={}, actualEventType={}",
                    record.topic(), record.partition(), record.offset(), envelope.eventType());
            throw new AuctionBidFeeEventValidationException(ErrorCode.AUCTION_BID_FEE_EVENT_REQUIRED);
        }
        if (envelope.source() == null || envelope.source().isBlank()) {
            log.warn("경매 입찰 보증금 처리 요청 source 누락: topic={}, partition={}, offset={}",
                    record.topic(), record.partition(), record.offset());
            throw new AuctionBidFeeEventValidationException(ErrorCode.AUCTION_BID_FEE_EVENT_REQUIRED);
        }
        if (envelope.aggregateId() == null) {
            log.warn("경매 입찰 보증금 처리 요청 aggregateId 누락: topic={}, partition={}, offset={}",
                    record.topic(), record.partition(), record.offset());
            throw new AuctionBidFeeEventValidationException(ErrorCode.AUCTION_BID_FEE_AUCTION_ID_REQUIRED);
        }
        if (envelope.occurredAt() == null) {
            log.warn("경매 입찰 보증금 처리 요청 occurredAt 누락: topic={}, partition={}, offset={}",
                    record.topic(), record.partition(), record.offset());
            throw new AuctionBidFeeEventValidationException(ErrorCode.AUCTION_BID_FEE_EVENT_REQUIRED);
        }
        if (envelope.traceId() == null || envelope.traceId().isBlank()) {
            log.warn("경매 입찰 보증금 처리 요청 traceId 누락: topic={}, partition={}, offset={}",
                    record.topic(), record.partition(), record.offset());
            throw new AuctionBidFeeEventValidationException(ErrorCode.AUCTION_BID_FEE_EVENT_REQUIRED);
        }
        if (envelope.payload() == null) {
            log.warn("경매 입찰 보증금 처리 요청 payload 누락: topic={}, partition={}, offset={}",
                    record.topic(), record.partition(), record.offset());
            throw new AuctionBidFeeEventValidationException(ErrorCode.AUCTION_BID_FEE_EVENT_REQUIRED);
        }
        if (!Objects.equals(envelope.aggregateId(), envelope.payload().auctionId())) {
            log.warn("경매 입찰 보증금 처리 요청 aggregateId 불일치: topic={}, partition={}, offset={}, aggregateId={}, payloadAuctionId={}",
                    record.topic(), record.partition(), record.offset(), envelope.aggregateId(),
                    envelope.payload().auctionId());
            throw new AuctionBidFeeEventValidationException(ErrorCode.AUCTION_BID_FEE_AUCTION_ID_REQUIRED);
        }
        if (envelope.recipientId() != null
                && !Objects.equals(envelope.recipientId(), envelope.payload().highestBidderId())) {
            log.warn("경매 입찰 보증금 처리 요청 recipientId 불일치: topic={}, partition={}, offset={}, recipientId={}, payloadHighestBidderId={}",
                    record.topic(), record.partition(), record.offset(), envelope.recipientId(),
                    envelope.payload().highestBidderId());
            throw new AuctionBidFeeEventValidationException(ErrorCode.AUCTION_BID_FEE_HIGHEST_BIDDER_REQUIRED);
        }
    }

    private void validateEvent(BidFeeChargeRequestMessage event) {
        if (event == null) {
            throw new AuctionBidFeeEventValidationException(ErrorCode.AUCTION_BID_FEE_EVENT_REQUIRED);
        }
        if (event.auctionId() == null) {
            throw new AuctionBidFeeEventValidationException(ErrorCode.AUCTION_BID_FEE_AUCTION_ID_REQUIRED);
        }
        if (event.highestBidderId() == null) {
            throw new AuctionBidFeeEventValidationException(ErrorCode.AUCTION_BID_FEE_HIGHEST_BIDDER_REQUIRED);
        }
        if (event.highestBidderFee() == null || event.highestBidderFee().compareTo(BigDecimal.ZERO) <= 0) {
            throw new AuctionBidFeeEventValidationException(ErrorCode.AUCTION_BID_FEE_HIGHEST_FEE_INVALID);
        }
    }

    private AuctionDepositResult processWithHeldConflictRetry(AuctionDepositCommand command) {
        DataIntegrityViolationException lastError = null;
        for (int attempt = 1; attempt <= MAX_HELD_CONFLICT_RETRY; attempt++) {
            try {
                return auctionDepositService.processAuctionDeposit(command);
            } catch (DataIntegrityViolationException e) {
                lastError = e;
                log.warn("auction_deposit HELD UNIQUE 충돌 — 재시도 {}/{}: auctionId={}, bidId={}",
                        attempt, MAX_HELD_CONFLICT_RETRY, command.auctionId(), command.bidId());
                try {
                    Thread.sleep(50L * attempt);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw lastError;
                }
            }
        }
        throw lastError;
    }

    private AuctionDepositCommand toCommand(BidFeeChargeRequestMessage event) {
        return new AuctionDepositCommand(
                event.bidId(),
                event.auctionId(),
                event.highestBidderId(),
                event.highestBidderFee()
        );
    }

    private void publishSuccess(AuctionDepositResult result) {
        resultOutboxEventSaver.saveSuccess(BID_FEE_CHARGE_SUCCEEDED_EVENT_TYPE,
                succeededMessage(result.bidId(), result.auctionId()));
    }

    private void publishFailure(BidFeeChargeRequestMessage event, String errorCode, String errorMessage) {
        resultOutboxEventSaver.saveFailure(BID_FEE_CHARGE_FAILED_EVENT_TYPE, failedMessage(event, errorCode, errorMessage));
    }

    private BidFeeChargeSucceededMessage succeededMessage(UUID bidId, UUID auctionId) {
        return new BidFeeChargeSucceededMessage(identifierGenerator.generateUuid(), bidId, auctionId, nowAsInstant());
    }

    private BidFeeChargeFailedMessage failedMessage(BidFeeChargeRequestMessage event, String errorCode, String errorMessage) {
        return new BidFeeChargeFailedMessage(
                identifierGenerator.generateUuid(),
                event.bidId(),
                event.auctionId(),
                errorCode,
                errorMessage,
                nowAsInstant()
        );
    }

    private String summarizePayload(String payload) {
        if (payload == null || payload.isBlank()) {
            return "<empty>";
        }
        String normalized = payload.replaceAll("\\s+", " ").trim();
        return normalized.length() <= 300 ? normalized : normalized.substring(0, 300) + "...";
    }

    private Instant nowAsInstant() {
        return timeProvider.now().atZone(KOREA_ZONE_ID).toInstant();
    }
}
