package com.goods.payment.characterization;

import static org.assertj.core.api.Assertions.assertThat;

import com.goods.payment.application.dto.AuctionDepositCommand;
import com.goods.payment.application.service.AuctionDepositService;
import com.goods.payment.infrastructure.messaging.kafka.AuctionBidFeeRefundRequestedEventConsumer;
import java.math.BigDecimal;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class AuctionDepositRefundCharacterizationTest extends PaymentCharacterizationTest {

    @Autowired
    private AuctionDepositService auctionDepositService;

    @Autowired
    private AuctionBidFeeRefundRequestedEventConsumer consumer;

    @Test
    void 보증금_반환_요청이_오면_입찰자_지갑으로_보증금이_돌아온다() {
        // given
        UUID bidderId = memberWithBalance(10_000);
        UUID bidId = UUID.randomUUID();
        UUID auctionId = UUID.randomUUID();
        holdDeposit(bidId, auctionId, bidderId, 3_000);

        // when
        consumer.listen(refundRequested(bidId, auctionId, bidderId));

        // then
        assertThat(balanceOf(bidderId)).isEqualTo(10_000);
    }

    @Test
    void 같은_보증금_반환_요청이_다시_와도_한_번만_돌려준다() {
        // given
        UUID bidderId = memberWithBalance(10_000);
        UUID bidId = UUID.randomUUID();
        UUID auctionId = UUID.randomUUID();
        holdDeposit(bidId, auctionId, bidderId, 3_000);
        consumer.listen(refundRequested(bidId, auctionId, bidderId));

        // when
        consumer.listen(refundRequested(bidId, auctionId, bidderId));

        // then
        assertThat(balanceOf(bidderId)).isEqualTo(10_000);
    }

    private void holdDeposit(UUID bidId, UUID auctionId, UUID bidderId, long amount) {
        auctionDepositService.processAuctionDeposit(
                new AuctionDepositCommand(bidId, auctionId, bidderId, BigDecimal.valueOf(amount)));
        assertThat(balanceOf(bidderId)).isEqualTo(10_000 - amount);
    }

    private ConsumerRecord<String, String> refundRequested(UUID bidId, UUID auctionId, UUID bidderId) {
        String json = """
                {
                  "eventId": "%s",
                  "eventType": "BID_FEE_REFUND_REQUESTED",
                  "source": "auction-service",
                  "aggregateId": "%s",
                  "recipientId": "%s",
                  "occurredAt": "2026-01-01T03:00:00Z",
                  "traceId": "%s",
                  "payload": {"bidId": "%s", "auctionId": "%s", "bidderId": "%s"}
                }
                """.formatted(UUID.randomUUID(), auctionId, bidderId, UUID.randomUUID(), bidId, auctionId, bidderId);
        return new ConsumerRecord<>("auction.bid-fee.refund.requested", 0, 0L, auctionId.toString(), json);
    }
}
