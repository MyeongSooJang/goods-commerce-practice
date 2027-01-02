package com.goods.auction.infrastructure.messaging.kafka.consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import com.goods.auction.application.event.BidFailedEvent;
import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.entity.Bid;
import com.goods.auction.domain.enumtype.BidFailureReason;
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
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class BidFeeChargeFailedConsumerTest {

    @Mock
    BidRepository bidRepository;
    @Mock
    ApplicationEventPublisher applicationEventPublisher;

    BidFeeChargeFailedConsumer consumer;
    ObjectMapper objectMapper;

    private Auction auction;

    @BeforeEach
    void setUp() {
        objectMapper = JsonMapper.builder().build();

        consumer = new BidFeeChargeFailedConsumer(bidRepository, applicationEventPublisher, objectMapper);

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
            "INSUFFICIENT_WALLET_BALANCE, INSUFFICIENT_BALANCE",
            "AUCTION_DEPOSIT_NOT_HIGHER, HIGHER_BID_EXISTS",
            "WALLET_NOT_FOUND, UNKNOWN"
    })
    void 입찰이_실패하면_이유를_구분해_알린다(String errorCode, BidFailureReason expectedReason) throws Exception {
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

        then(applicationEventPublisher).should()
                .publishEvent(new BidFailedEvent(bid.getBidderId(), expectedReason));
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
