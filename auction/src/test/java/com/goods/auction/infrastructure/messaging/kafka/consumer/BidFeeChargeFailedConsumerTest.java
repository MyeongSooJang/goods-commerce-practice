package com.goods.auction.infrastructure.messaging.kafka.consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.entity.Bid;
import com.goods.auction.domain.enumtype.BidStatus;
import com.goods.auction.domain.repository.BidRepository;
import com.goods.auction.infrastructure.messaging.kafka.message.BidFeeChargeFailedMessage;
import com.goods.common.event.contract.EventEnvelope;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

@ExtendWith(MockitoExtension.class)
class BidFeeChargeFailedConsumerTest {

    @Mock
    BidRepository bidRepository;
    @Mock
    SimpMessagingTemplate messagingTemplate;

    BidFeeChargeFailedConsumer consumer;
    ObjectMapper objectMapper;

    private Auction auction;

    @BeforeEach
    void setUp() {
        objectMapper = JsonMapper.builder().build();

        consumer = new BidFeeChargeFailedConsumer(bidRepository, messagingTemplate, objectMapper);

        LocalDateTime now = LocalDateTime.now();

        auction = Auction.create(UUID.randomUUID(),
                                 "테스트 상품",
                                 "test/thumbnail.jpg",
                                 UUID.randomUUID(),
                                 new BigDecimal("10000"),
                                 new BigDecimal("1000"),
                                 now,
                                 now.plusHours(1));
        auction.start();
    }

    @Test
    void 상태가_PENDING인_입찰_수신시_CANCELED로_전이() throws Exception {

        Bid bid = Bid.placePending(auction,
                                   UUID.randomUUID(),
                                   new BigDecimal("11000"),
                                   LocalDateTime.now());

        BidFeeChargeFailedMessage message = new BidFeeChargeFailedMessage(UUID.randomUUID(),
                                                                          bid.getBidId(),
                                                                          auction.getAuctionId(),
                                                                          "INSUFFICIENT_WALLET_BALANCE",
                                                                          "잔액 부족",
                                                                          Instant.now());

        given(bidRepository.findById(bid.getBidId())).willReturn(Optional.of(bid));

        consumer.handle(toEnvelopeJson(message));

        assertThat(bid.getStatus()).isEqualTo(BidStatus.CANCELED);
    }

    @ParameterizedTest
    @CsvSource({
            "INSUFFICIENT_WALLET_BALANCE, 입찰에 실패했습니다. 잔액을 확인해주세요.",
            "AUCTION_DEPOSIT_NOT_HIGHER, 입찰에 실패했습니다. 이미 같거나 더 높은 입찰이 있습니다.",
            "WALLET_NOT_FOUND, 입찰에 실패했습니다. 잠시 후 다시 시도해주세요."
    })
    void 입찰이_실패하면_이유에_맞는_안내를_입찰자에게_보낸다(String errorCode, String expectedMessage) throws Exception {
        Bid bid = Bid.placePending(auction,
                                   UUID.randomUUID(),
                                   new BigDecimal("11000"),
                                   LocalDateTime.now());
        given(bidRepository.findById(bid.getBidId())).willReturn(Optional.of(bid));

        consumer.handle(toEnvelopeJson(new BidFeeChargeFailedMessage(UUID.randomUUID(),
                                                                     bid.getBidId(),
                                                                     auction.getAuctionId(),
                                                                     errorCode,
                                                                     "payment 메시지",
                                                                     Instant.now())));

        then(messagingTemplate).should()
                .convertAndSend("/topic/users/" + bid.getBidderId(), (Object) expectedMessage);
    }

    @Test
    void 낮은_입찰이_실패해도_확정된_최고가는_그대로다() throws Exception {
        auction.updateHighestPrice(new BigDecimal("15000"));
        Bid bid = Bid.placePending(auction,
                                   UUID.randomUUID(),
                                   new BigDecimal("12000"),
                                   LocalDateTime.now());
        given(bidRepository.findById(bid.getBidId())).willReturn(Optional.of(bid));

        consumer.handle(toEnvelopeJson(new BidFeeChargeFailedMessage(UUID.randomUUID(),
                                                                     bid.getBidId(),
                                                                     auction.getAuctionId(),
                                                                     "AUCTION_DEPOSIT_NOT_HIGHER",
                                                                     "payment 메시지",
                                                                     Instant.now())));

        assertThat(auction.getCurrentHighestPrice()).isEqualByComparingTo("15000");
    }

    @Test
    void PENDING이_아닌_상태면_무시() throws Exception {
        Bid bid = Bid.place(auction,
                            UUID.randomUUID(),
                            new BigDecimal("11000"));

        BidFeeChargeFailedMessage message = new BidFeeChargeFailedMessage(UUID.randomUUID(),
                                                                          bid.getBidId(),
                                                                          auction.getAuctionId(),
                                                                          "INSUFFICIENT_WALLET_BALANCE",
                                                                          "잔액 부족",
                                                                          Instant.now());

        given(bidRepository.findById(bid.getBidId())).willReturn(Optional.of(bid));

        consumer.handle(toEnvelopeJson(message));

        assertThat(bid.getStatus()).isEqualTo(BidStatus.ACTIVE);
    }

    private String toEnvelopeJson(BidFeeChargeFailedMessage message) throws Exception {
        EventEnvelope<BidFeeChargeFailedMessage> envelope = new EventEnvelope<>(
                UUID.randomUUID(),
                "BID_FEE_CHARGE_FAILED",
                "payment-service",
                message.auctionId(),
                null,
                Instant.now(),
                "mock-trace-id",
                message
        );
        return objectMapper.writeValueAsString(envelope);
    }
}
