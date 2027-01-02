package com.goods.payment.infrastructure.messaging.kafka;

import com.goods.payment.application.service.AuctionDepositForfeitService;
import com.goods.payment.infrastructure.messaging.kafka.contract.BidFeeForfeitRequestedMessage;
import com.goods.common.event.contract.EventEnvelope;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Slf4j
@Component
public class AuctionBidFeeForfeitRequestedEventConsumer {

    private static final TypeReference<EventEnvelope<BidFeeForfeitRequestedMessage>> ENVELOPE_TYPE =
            new TypeReference<>() {};

    private final AuctionDepositForfeitService auctionDepositForfeitService;
    private final ObjectMapper objectMapper;

    public AuctionBidFeeForfeitRequestedEventConsumer(
            AuctionDepositForfeitService auctionDepositForfeitService,
            ObjectMapper objectMapper
    ) {
        this.auctionDepositForfeitService = auctionDepositForfeitService;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(
            topics = KafkaTopics.AUCTION_BID_FEE_FORFEIT_REQUESTED,
            groupId = KafkaConsumerGroups.PAYMENT_SERVICE,
            containerFactory = "auctionBidFeeForfeitRequestedKafkaListenerContainerFactory"
    )
    public void listen(ConsumerRecord<String, String> record) {
        String eventJson = record.value();
        log.info("경매 입찰 예치금 몰수 요청 이벤트 수신: topic={}, partition={}, offset={}, key={}",
                record.topic(), record.partition(), record.offset(), record.key());

        try {
            EventEnvelope<BidFeeForfeitRequestedMessage> envelope =
                    objectMapper.readValue(eventJson, ENVELOPE_TYPE);
            BidFeeForfeitRequestedMessage message = envelope.payload();

            log.info("경매 입찰 예치금 몰수 요청: bidId={}, auctionId={}, bidderId={}",
                    message.bidId(), message.auctionId(), message.bidderId());

            auctionDepositForfeitService.forfeit(message.bidId());
        } catch (Exception e) {
            log.error("경매 입찰 예치금 몰수 요청 처리 실패: topic={}, partition={}, offset={}, key={}",
                    record.topic(), record.partition(), record.offset(), record.key(), e);
            throw new RuntimeException(e);
        }
    }
}
