package com.goods.auction.infrastructure.messaging.kafka;

import com.goods.auction.application.event.OutboxEventPendingTrigger;
import com.goods.auction.application.port.AuctionEventPort;
import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.entity.Bid;
import com.goods.auction.domain.entity.OutboxEvent;
import com.goods.auction.domain.repository.OutboxEventRepository;
import com.goods.auction.infrastructure.messaging.kafka.message.AuctionClosedSoldPayload;
import com.goods.auction.infrastructure.messaging.kafka.message.AuctionClosedUnsoldPayload;
import com.goods.auction.infrastructure.messaging.kafka.message.AuctionWonPayload;
import com.goods.auction.infrastructure.messaging.kafka.message.BidFeeChargeRequestedMessage;
import com.goods.auction.infrastructure.messaging.kafka.message.BidFeeForfeitRequestedMessage;
import com.goods.auction.infrastructure.messaging.kafka.message.BidFeeRefundRequestedMessage;
import com.goods.auction.infrastructure.messaging.kafka.message.PaidOrderCancelRequestedMessage;
import com.goods.common.event.contract.EventEnvelope;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * {@link AuctionEventPort}의 Kafka 구현이다.
 * 보증금 차감·몰수 요청, 낙찰·승계·유찰·결제 안내, 몰수한 보증금 반환 요청, 결제된 주문 취소 요청은 outbox에 저장해 커밋 뒤 릴레이가 보내고, 나머지는 바로 Kafka로 보낸다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class KafkaAuctionEventAdapter implements AuctionEventPort {

    private static final String SOURCE = "auction-service";
    private static final String TRACE_ID = "mock-trace-id";

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final OutboxEventRepository outboxEventRepository;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final ObjectMapper objectMapper;

    @Override
    public void requestBidFeeCharge(UUID bidId, UUID auctionId, UUID bidderId, BigDecimal fee) {
        EventEnvelope<BidFeeChargeRequestedMessage> envelope = envelope(
                AuctionEventTypes.AUCTION_BID_FEE_CHARGE_REQUESTED, auctionId, bidderId,
                new BidFeeChargeRequestedMessage(bidId, auctionId, bidderId, fee));
        saveOutbox(OutboxEvent.create(bidId, "BID", "BID_FEE_CHARGE_REQUESTED",
                KafkaTopics.BID_FEE_CHARGE_REQUESTED, auctionId.toString(), serializeForOutbox(envelope)));
    }

    @Override
    public void announceAuctionWon(Auction auction, Bid winningBid) {
        saveWinOutbox(KafkaTopics.AUCTION_WON, AuctionEventTypes.AUCTION_WON, auction, winningBid);
    }

    @Override
    public void announceSecondWon(Auction auction, Bid secondBid) {
        saveWinOutbox(KafkaTopics.AUCTION_SECOND_WON, AuctionEventTypes.AUCTION_SECOND_WON, auction, secondBid);
    }

    @Override
    public void remindPayment(Auction auction, Bid winningBid) {
        saveWinOutbox(KafkaTopics.AUCTION_PAYMENT_REMINDER, AuctionEventTypes.AUCTION_PAYMENT_REMINDER, auction, winningBid);
    }

    @Override
    public void requestBidFeeForfeit(Bid forfeitedBid) {
        UUID auctionId = forfeitedBid.getAuction().getAuctionId();
        EventEnvelope<BidFeeForfeitRequestedMessage> envelope = envelope(
                AuctionEventTypes.BID_FEE_FORFEIT_REQUESTED, auctionId, forfeitedBid.getBidderId(),
                new BidFeeForfeitRequestedMessage(forfeitedBid.getBidId(), auctionId, forfeitedBid.getBidderId()));
        saveOutbox(OutboxEvent.create(forfeitedBid.getBidId(), "BID", AuctionEventTypes.BID_FEE_FORFEIT_REQUESTED,
                KafkaTopics.BID_FEE_FORFEIT_REQUESTED, auctionId.toString(), serializeForOutbox(envelope)));
    }

    @Override
    public void requestForfeitedDepositReturn(Bid forfeitedBid) {
        UUID bidId = forfeitedBid.getBidId();
        UUID auctionId = forfeitedBid.getAuction().getAuctionId();
        EventEnvelope<BidFeeRefundRequestedMessage> envelope = envelope(
                AuctionEventTypes.AUCTION_BID_FEE_REFUND_REQUESTED, auctionId, forfeitedBid.getBidderId(),
                new BidFeeRefundRequestedMessage(bidId, auctionId, forfeitedBid.getBidderId()));
        saveOutbox(OutboxEvent.create(bidId, "BID", AuctionEventTypes.AUCTION_BID_FEE_REFUND_REQUESTED,
                KafkaTopics.BID_FEE_REFUND_REQUESTED, bidId.toString(), serializeForOutbox(envelope)));
    }

    @Override
    public void requestPaidOrderCancel(UUID auctionId, UUID orderId, UUID buyerId) {
        EventEnvelope<PaidOrderCancelRequestedMessage> envelope = envelope(
                AuctionEventTypes.PAID_ORDER_CANCEL_REQUESTED, auctionId, buyerId,
                new PaidOrderCancelRequestedMessage(auctionId, orderId, buyerId));
        saveOutbox(OutboxEvent.create(auctionId, "AUCTION", AuctionEventTypes.PAID_ORDER_CANCEL_REQUESTED,
                KafkaTopics.PAID_ORDER_CANCEL_REQUESTED, orderId.toString(), serializeForOutbox(envelope)));
    }

    @Override
    public void requestBidFeeRefund(UUID bidId, UUID auctionId, UUID bidderId) {
        send(KafkaTopics.BID_FEE_REFUND_REQUESTED, bidId.toString(), "bid-fee-refund",
                envelope(AuctionEventTypes.AUCTION_BID_FEE_REFUND_REQUESTED, auctionId, bidderId,
                        new BidFeeRefundRequestedMessage(bidId, auctionId, bidderId)));
    }

    @Override
    public void notifyOutbid(UUID auctionId, UUID outbidBidderId) {
        send(KafkaTopics.BID_OUTBID, auctionId.toString(), "bid-outbid",
                envelope(AuctionEventTypes.AUCTION_BID_OUTBID, auctionId, outbidBidderId, null));
    }

    @Override
    public void announceClosedSold(Auction auction, BigDecimal finalPrice) {
        send(KafkaTopics.AUCTION_CLOSED, auction.getAuctionId().toString(), "auction-closed-sold",
                envelope(AuctionEventTypes.AUCTION_CLOSED_SOLD, auction.getAuctionId(), auction.getSellerId(),
                        new AuctionClosedSoldPayload(auction.getProductTitle(), finalPrice)));
    }

    @Override
    public void announceClosedUnsold(Auction auction) {
        EventEnvelope<AuctionClosedUnsoldPayload> envelope = envelope(
                AuctionEventTypes.AUCTION_CLOSED_UNSOLD, auction.getAuctionId(), auction.getSellerId(),
                new AuctionClosedUnsoldPayload(auction.getProductTitle(), auction.getProductId()));
        saveOutbox(OutboxEvent.create(auction.getAuctionId(), "AUCTION", AuctionEventTypes.AUCTION_CLOSED_UNSOLD,
                KafkaTopics.AUCTION_CLOSED, auction.getAuctionId().toString(), serializeForOutbox(envelope)));
    }

    private void saveWinOutbox(String topic,
                               String eventType,
                               Auction auction,
                               Bid bid)
    {
        EventEnvelope<AuctionWonPayload> envelope = envelope(
                eventType, auction.getAuctionId(), bid.getBidderId(),
                new AuctionWonPayload(auction.getProductTitle(),
                                      auction.getThumbnailKey(),
                                      bid.getBidPrice(),
                                      auction.getProductId(),
                                      auction.getSellerId(),
                                      bid.paymentAmount(),
                                      auction.getPaymentDueAt()));
        saveOutbox(OutboxEvent.create(auction.getAuctionId(), "AUCTION", eventType,
                topic, auction.getAuctionId().toString(), serializeForOutbox(envelope)));
    }

    private <T> EventEnvelope<T> envelope(String eventType, UUID aggregateId, UUID recipientId, T payload) {
        return new EventEnvelope<>(UUID.randomUUID(), eventType, SOURCE, aggregateId, recipientId,
                Instant.now(), TRACE_ID, payload);
    }

    /** 호출한 트랜잭션에 outbox를 저장하고, 커밋 뒤 릴레이가 돌도록 트리거를 남긴다. */
    private void saveOutbox(OutboxEvent outboxEvent) {
        outboxEventRepository.save(outboxEvent);
        applicationEventPublisher.publishEvent(new OutboxEventPendingTrigger());
    }

    private String serializeForOutbox(EventEnvelope<?> envelope) {
        try {
            return objectMapper.writeValueAsString(envelope);
        } catch (JacksonException e) {
            throw new IllegalStateException("Outbox 이벤트 직렬화 실패", e);
        }
    }

    /** 바로 보낸다. 직렬화나 전송에 실패하면 로그만 남긴다. */
    private void send(String topic, String key, String label, EventEnvelope<?> envelope) {
        String json;
        try {
            json = objectMapper.writeValueAsString(envelope);
        } catch (JacksonException e) {
            log.error("{} 이벤트 직렬화 실패: key={}", label, key, e);
            return;
        }
        kafkaTemplate.send(topic, key, json).whenComplete((result, ex) -> {
            if (ex != null) {
                log.error("{} 이벤트 발행 실패: key={}, aggregateId={}, recipientId={}",
                        label, key, envelope.aggregateId(), envelope.recipientId(), ex);
            } else {
                log.debug("{} 이벤트 발행 성공: key={}", label, key);
            }
        });
    }
}
