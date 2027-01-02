package com.goods.payment.infrastructure.messaging.kafka;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.goods.payment.application.service.AuctionDepositForfeitService;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

class AuctionBidFeeForfeitRequestedEventConsumerTest {

    private final AuctionDepositForfeitService forfeitService = mock(AuctionDepositForfeitService.class);
    private final AuctionBidFeeForfeitRequestedEventConsumer consumer =
            new AuctionBidFeeForfeitRequestedEventConsumer(forfeitService, JsonMapper.builder().build());

    @Test
    void 몰수_요청_메시지의_입찰_id로_몰수를_요청한다() {
        UUID bidId = UUID.randomUUID();
        String json = """
                {
                  "eventId": "%s",
                  "eventType": "BID_FEE_FORFEIT_REQUESTED",
                  "source": "auction-service",
                  "aggregateId": "%s",
                  "recipientId": "%s",
                  "occurredAt": "2026-01-01T03:00:00Z",
                  "traceId": "trace",
                  "payload": {"bidId": "%s", "auctionId": "%s", "bidderId": "%s"}
                }
                """.formatted(UUID.randomUUID(),
                              UUID.randomUUID(),
                              UUID.randomUUID(),
                              bidId,
                              UUID.randomUUID(),
                              UUID.randomUUID());

        consumer.listen(record(json));

        verify(forfeitService).forfeit(bidId);
    }

    @Test
    void 깨진_메시지는_재시도와_DLQ_처리를_위해_예외를_던진다() {
        assertThatThrownBy(() -> consumer.listen(record("{broken")))
                .isInstanceOf(RuntimeException.class)
                .hasCauseInstanceOf(JacksonException.class);
        verifyNoInteractions(forfeitService);
    }

    private ConsumerRecord<String, String> record(String json) {
        return new ConsumerRecord<>(KafkaTopics.AUCTION_BID_FEE_FORFEIT_REQUESTED,
                                    0,
                                    0L,
                                    "key",
                                    json);
    }
}
