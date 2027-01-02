package com.goods.auction.infrastructure.messaging.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.entity.Bid;
import com.goods.auction.domain.entity.OutboxEvent;
import com.goods.auction.domain.repository.OutboxEventRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class KafkaAuctionEventAdapterTest {

    private static final LocalDateTime STARTED_AT = LocalDateTime.of(2027, 1, 1, 12, 0);

    @Test
    @SuppressWarnings("unchecked")
    void 유찰은_상품_ID를_담아_outbox에_저장한다() {
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        OutboxEventRepository outboxEventRepository = mock(OutboxEventRepository.class);
        JsonMapper objectMapper = JsonMapper.builder().build();
        KafkaAuctionEventAdapter adapter = new KafkaAuctionEventAdapter(
                kafkaTemplate, outboxEventRepository, mock(ApplicationEventPublisher.class), objectMapper);
        UUID productId = UUID.randomUUID();
        Auction auction = Auction.create(productId,
                                         "경매 상품",
                                         "test/thumbnail.jpg",
                                         UUID.randomUUID(),
                                         new BigDecimal("10000"),
                                         new BigDecimal("1000"),
                                         STARTED_AT,
                                         STARTED_AT.plusHours(1));

        adapter.announceClosedUnsold(auction);

        ArgumentCaptor<OutboxEvent> saved = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository).save(saved.capture());
        JsonNode message = objectMapper.readTree(saved.getValue().getPayload());
        assertThat(saved.getValue().getTopic()).isEqualTo("auction.closed");
        assertThat(message.get("eventType").asString()).isEqualTo("AUCTION_CLOSED_UNSOLD");
        assertThat(message.get("payload").get("productId").asString()).isEqualTo(productId.toString());
        assertThat(message.get("payload").get("auctionTitle").asString()).isEqualTo("경매 상품");
        verifyNoInteractions(kafkaTemplate);
    }

    @Test
    @SuppressWarnings("unchecked")
    void 몰수한_보증금의_반환_요청은_입찰_ID를_담아_outbox에_저장한다() {
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);
        OutboxEventRepository outboxEventRepository = mock(OutboxEventRepository.class);
        JsonMapper objectMapper = JsonMapper.builder().build();
        KafkaAuctionEventAdapter adapter = new KafkaAuctionEventAdapter(
                kafkaTemplate, outboxEventRepository, mock(ApplicationEventPublisher.class), objectMapper);
        Auction auction = Auction.create(UUID.randomUUID(),
                                         "경매 상품",
                                         "test/thumbnail.jpg",
                                         UUID.randomUUID(),
                                         new BigDecimal("10000"),
                                         new BigDecimal("1000"),
                                         STARTED_AT,
                                         STARTED_AT.plusHours(1));
        Bid bid = Bid.place(auction, UUID.randomUUID(), new BigDecimal("100000"));

        adapter.requestForfeitedDepositReturn(bid);

        ArgumentCaptor<OutboxEvent> saved = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository).save(saved.capture());
        JsonNode payload = objectMapper.readTree(saved.getValue().getPayload()).get("payload");
        assertThat(saved.getValue().getTopic()).isEqualTo("auction.bid-fee.refund.requested");
        assertThat(payload.get("bidId").asString()).isEqualTo(bid.getBidId().toString());
        assertThat(payload.get("bidderId").asString()).isEqualTo(bid.getBidderId().toString());
        verifyNoInteractions(kafkaTemplate);
    }
}
