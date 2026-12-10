package com.goods.auction.infrastructure.messaging.kafka.consumer;

import com.goods.auction.application.dto.BidConfirmationResult;
import com.goods.auction.application.service.BidConfirmationBatchService;
import com.goods.auction.infrastructure.messaging.kafka.KafkaTopics;
import com.goods.auction.infrastructure.messaging.kafka.message.BidFeeChargeCompletedMessage;
import com.goods.auction.infrastructure.messaging.kafka.publisher.KafkaBidFeeRefundRequestedPublisher;
import com.goods.auction.infrastructure.messaging.kafka.publisher.KafkaBidOutbidEventPublisher;
import com.goods.common.event.contract.EventEnvelope;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.listener.BatchListenerFailedException;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * payment의 결제 성공 결과를 묶음으로 받아 경매별로 한 트랜잭션씩 확정한다.
 * 경매 안에서는 결과가 도착한 순서를 지킨다. 환불 요청·밀림 알림은 확정이 커밋된 뒤에 발행한다.
 * 묶음 확정이 실패하면 그 경매의 결과를 기존 건별 경로({@link BidFeeChargeCompletedConsumer#handle})로 처리한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BidFeeChargeCompletedBatchConsumer {

    private static final TypeReference<EventEnvelope<BidFeeChargeCompletedMessage>> ENVELOPE_TYPE =
            new TypeReference<>() {
            };

    private final BidConfirmationBatchService bidConfirmationBatchService;
    private final BidFeeChargeCompletedConsumer singleResultConsumer;
    private final KafkaBidFeeRefundRequestedPublisher bidFeeRefundRequestedPublisher;
    private final KafkaBidOutbidEventPublisher bidOutbidEventPublisher;
    private final ObjectMapper objectMapper;

    private record ReceivedResult(int recordIndex, String payload, UUID bidId) {
    }

    @KafkaListener(topics = KafkaTopics.BID_FEE_CHARGE_COMPLETED,
            containerFactory = "bidFeeChargeCompletedBatchKafkaListenerContainerFactory")
    public void listen(List<ConsumerRecord<String, String>> records) {
        Map<UUID, List<ReceivedResult>> resultsByAuction = new LinkedHashMap<>();
        for (int index = 0; index < records.size(); index++) {
            String payload = records.get(index).value();
            try {
                BidFeeChargeCompletedMessage message = objectMapper.readValue(payload, ENVELOPE_TYPE).payload();
                resultsByAuction.computeIfAbsent(message.auctionId(), auctionId -> new ArrayList<>())
                        .add(new ReceivedResult(index, payload, message.bidId()));
            } catch (RuntimeException e) {
                // 읽지 못한 레코드 앞의 결과를 먼저 처리해야, 프레임워크가 그 앞까지 오프셋을 확정한다.
                confirmEachAuction(resultsByAuction);
                throw new BatchListenerFailedException("결제 성공 결과 역직렬화 실패", e, index);
            }
        }
        confirmEachAuction(resultsByAuction);
    }

    private void confirmEachAuction(Map<UUID, List<ReceivedResult>> resultsByAuction) {
        resultsByAuction.forEach(this::confirmAuction);
        resultsByAuction.clear();
    }

    private void confirmAuction(UUID auctionId, List<ReceivedResult> results) {
        List<UUID> bidIds = results.stream().map(ReceivedResult::bidId).toList();
        BidConfirmationResult confirmation;
        try {
            confirmation = bidConfirmationBatchService.confirmAll(auctionId, bidIds);
        } catch (RuntimeException e) {
            log.warn("경매 입찰 묶음 확정 실패 — 건별 처리로 전환: auctionId={}, size={}", auctionId, results.size(), e);
            confirmOneByOne(results);
            return;
        }
        publishAfterCommit(auctionId, confirmation);
    }

    private void confirmOneByOne(List<ReceivedResult> results) {
        for (ReceivedResult result : results) {
            try {
                singleResultConsumer.handle(result.payload());
            } catch (Exception e) {
                throw new BatchListenerFailedException("결제 성공 결과 건별 처리 실패", e, result.recordIndex());
            }
        }
    }

    /** confirmAll의 트랜잭션은 반환 시점에 이미 커밋돼 있다. */
    private void publishAfterCommit(UUID auctionId, BidConfirmationResult confirmation) {
        confirmation.refundTargets().forEach(target ->
                bidFeeRefundRequestedPublisher.publish(target.bidId(), target.auctionId(), target.bidderId()));
        confirmation.outbidBidderIds().forEach(bidderId -> bidOutbidEventPublisher.publish(auctionId, bidderId));
    }
}
