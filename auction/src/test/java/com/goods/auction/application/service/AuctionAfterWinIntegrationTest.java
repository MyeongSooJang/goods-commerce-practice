package com.goods.auction.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.entity.Bid;
import com.goods.auction.domain.enumtype.AuctionStatus;
import com.goods.auction.domain.repository.AuctionRepository;
import com.goods.auction.domain.repository.BidRepository;
import com.goods.auction.infrastructure.messaging.kafka.consumer.LostWinPaymentRefundedConsumer;
import com.goods.auction.infrastructure.messaging.kafka.consumer.OrderConfirmedConsumer;
import com.goods.common.security.auth.constant.AuthHeaders;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@Transactional
class AuctionAfterWinIntegrationTest {

    private static final LocalDateTime WON_AT = LocalDateTime.of(2027, 1, 1, 12, 0);
    private static final LocalDateTime PAYMENT_DUE_AT = WON_AT.plusHours(24);

    @Autowired
    WebApplicationContext webApplicationContext;
    @Autowired
    AuctionRepository auctionRepository;
    @Autowired
    BidRepository bidRepository;
    @Autowired
    AuctionCloseService auctionCloseService;
    @Autowired
    AuctionWinnerChangeService auctionWinnerChangeService;
    @Autowired
    AuctionPaymentReminderService auctionPaymentReminderService;
    @Autowired
    OrderConfirmedConsumer orderConfirmedConsumer;
    @Autowired
    LostWinPaymentRefundedConsumer lostWinPaymentRefundedConsumer;
    @Autowired
    EntityManager entityManager;
    @Autowired
    JdbcTemplate jdbcTemplate;
    @Autowired
    ObjectMapper objectMapper;

    private MockMvc mockMvc;
    private final UUID sellerId = UUID.randomUUID();
    private final UUID firstBidderId = UUID.randomUUID();
    private final UUID secondBidderId = UUID.randomUUID();
    private UUID auctionId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    }

    private void saveWonAuction() {
        Auction auction = auctionStartingAt(WON_AT.minusHours(1));
        auction.start();
        auctionId = auctionRepository.save(auction).getAuctionId();
        saveOutbidBid(auction, UUID.randomUUID(), "80000");
        saveOutbidBid(auction, secondBidderId, "95000");
        bidRepository.save(Bid.place(auction, firstBidderId, new BigDecimal("100000")));
        flushAndClear();
        auctionCloseService.close(auctionId, WON_AT);
        flushAndClear();
    }

    private Auction auctionStartingAt(LocalDateTime startedAt) {
        return Auction.create(UUID.randomUUID(),
                              "낙찰 후 처리 테스트 상품",
                              "test/thumbnail.jpg",
                              sellerId,
                              new BigDecimal("10000"),
                              new BigDecimal("1000"),
                              startedAt,
                              startedAt.plusHours(1));
    }

    private void saveOutbidBid(Auction auction, UUID bidderId, String price) {
        Bid bid = Bid.place(auction, bidderId, new BigDecimal(price));
        bid.outbid();
        bidRepository.save(bid);
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }

    private JsonNode outboxMessage(String topic) {
        entityManager.flush();
        return objectMapper.readTree(jdbcTemplate.queryForObject(
                "select payload from auction.outbox_event where topic = ? and partition_key = ?",
                String.class,
                topic,
                auctionId.toString()));
    }

    private MockHttpServletRequestBuilder postAs(UUID memberId, String role, String action) {
        return post("/api/auctions/{auctionId}/" + action, auctionId)
                .header(AuthHeaders.MEMBER_ID, memberId)
                .header(AuthHeaders.MEMBER_ROLE, role)
                .header(AuthHeaders.SESSION_ID, UUID.randomUUID());
    }

    @Test
    void 낙찰_메시지에_결제_금액과_기한이_담긴다() {
        saveWonAuction();

        JsonNode message = outboxMessage("auction.won");

        assertThat(message.path("recipientId").asString()).isEqualTo(firstBidderId.toString());
        assertThat(message.path("payload").path("orderPrice").decimalValue()).isEqualByComparingTo("90000");
        assertThat(LocalDateTime.parse(message.path("payload").path("paymentDueAt").asString())).isEqualTo(PAYMENT_DUE_AT);
    }

    @Test
    void 기한이_지난_낙찰은_몰수되고_가장_높은_차순위가_전액으로_승계한다() {
        saveWonAuction();

        auctionWinnerChangeService.expire(auctionId, PAYMENT_DUE_AT.plusMinutes(1));

        assertThat(outboxMessage("auction.bid-fee.forfeit.requested").path("payload").path("bidderId").asString())
                .isEqualTo(firstBidderId.toString());
        JsonNode message = outboxMessage("auction.second-won");
        assertThat(message.path("recipientId").asString()).isEqualTo(secondBidderId.toString());
        assertThat(message.path("payload").path("orderPrice").decimalValue()).isEqualByComparingTo("95000");
        flushAndClear();
        assertThat(bidRepository.findWinner(auctionId)).get().extracting(Bid::getBidderId).isEqualTo(secondBidderId);
        assertThat(bidRepository.findWonBid(auctionId, firstBidderId)).get().extracting(Bid::isForfeited).isEqualTo(true);
    }

    @Test
    void 기한에서_1분이_지난_경매만_만료_대상으로_조회한다() {
        saveWonAuction();

        assertThat(auctionRepository.findPaymentExpiredIds(PAYMENT_DUE_AT.plusSeconds(59))).doesNotContain(auctionId);
        assertThat(auctionRepository.findPaymentExpiredIds(PAYMENT_DUE_AT.plusSeconds(60))).contains(auctionId);
    }

    @Test
    void 결제_대기_중인_상품은_경매_진행_중으로_조회한다() {
        saveWonAuction();

        assertThat(auctionRepository.existsInProgressByProductId(productId())).isTrue();
    }

    @Test
    void 일위와_이위가_모두_사지_않아_유찰된_상품은_경매_진행_중이_아니다() {
        saveWonAuction();
        auctionWinnerChangeService.giveUp(auctionId, firstBidderId, WON_AT.plusHours(1));
        flushAndClear();
        auctionWinnerChangeService.giveUp(auctionId, secondBidderId, WON_AT.plusHours(2));
        flushAndClear();

        assertThat(auctionRepository.existsInProgressByProductId(productId())).isFalse();
    }

    private UUID productId() {
        return auctionRepository.findById(auctionId).getProductId();
    }

    @Test
    void 기한_1시간_전_알림은_한_번만_보낸다() {
        saveWonAuction();
        LocalDateTime remindAt = PAYMENT_DUE_AT.minusHours(1);
        assertThat(auctionRepository.findPaymentReminderIds(remindAt.minusSeconds(1))).doesNotContain(auctionId);
        assertThat(auctionRepository.findPaymentReminderIds(remindAt)).contains(auctionId);

        auctionPaymentReminderService.remind(auctionId, remindAt);
        auctionPaymentReminderService.remind(auctionId, remindAt.plusMinutes(1));

        assertThat(outboxMessage("auction.payment.reminder").path("recipientId").asString())
                .isEqualTo(firstBidderId.toString());
        assertThat(auctionRepository.findPaymentReminderIds(remindAt.plusMinutes(1))).doesNotContain(auctionId);
    }

    @Test
    void 낙찰자가_포기를_요청하면_204를_반환하고_2위에게_넘긴다() throws Exception {
        saveWonAuction();

        mockMvc.perform(postAs(firstBidderId, "USER", "give-up")).andExpect(status().isNoContent());

        flushAndClear();
        assertThat(bidRepository.findWinner(auctionId)).get().extracting(Bid::getBidderId).isEqualTo(secondBidderId);
    }

    @Test
    void 낙찰자가_아닌_회원의_포기_요청은_403을_반환한다() throws Exception {
        saveWonAuction();

        mockMvc.perform(postAs(secondBidderId, "USER", "give-up"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("NOT_AUCTION_WINNER"));
    }

    @Test
    void 판매자가_시작_전_경매의_취소를_요청하면_204를_반환하고_취소한다() throws Exception {
        auctionId = auctionRepository.save(auctionStartingAt(LocalDateTime.now().plusDays(1))).getAuctionId();

        mockMvc.perform(postAs(sellerId, "SELLER", "cancel")).andExpect(status().isNoContent());

        flushAndClear();
        assertThat(auctionRepository.findById(auctionId).getStatus()).isEqualTo(AuctionStatus.CANCELED);
    }

    @Test
    void 기한_안에_결제한_1위의_주문_확정이_승계_뒤에_오면_주문_취소와_보증금_환불을_저장한다() throws Exception {
        UUID orderId = UUID.randomUUID();
        expireFirstWin();

        orderConfirmedConsumer.handle(orderMessage("ORDER_CONFIRMED", orderId, firstBidderId, PAYMENT_DUE_AT));
        orderConfirmedConsumer.handle(orderMessage("ORDER_CONFIRMED", orderId, firstBidderId, PAYMENT_DUE_AT));

        assertThat(outboxCount("auction.paid-order.cancel.requested", orderId)).isEqualTo(2);
        assertThat(outboxCount("auction.bid-fee.refund.requested", firstBidId())).isEqualTo(1);
    }

    @Test
    void 취소된_주문의_기한_안_결제가_환불됐다는_알림이_두_번_와도_보증금_환불은_한_번만_저장한다() {
        expireFirstWin();
        String message = orderMessage("ORDER_LOST_WIN_PAYMENT_REFUNDED", UUID.randomUUID(), firstBidderId, PAYMENT_DUE_AT);

        lostWinPaymentRefundedConsumer.handle(message);
        flushAndClear();
        lostWinPaymentRefundedConsumer.handle(message);

        assertThat(outboxCount("auction.bid-fee.refund.requested", firstBidId())).isEqualTo(1);
    }

    private void expireFirstWin() {
        saveWonAuction();
        auctionWinnerChangeService.expire(auctionId, PAYMENT_DUE_AT.plusMinutes(1));
        flushAndClear();
    }

    private UUID firstBidId() {
        return bidRepository.findWonBid(auctionId, firstBidderId).orElseThrow().getBidId();
    }

    private String orderMessage(String eventType,
                                UUID orderId,
                                UUID buyerId,
                                LocalDateTime paidAt)
    {
        return """
                {"eventId": "%s", "eventType": "%s", "source": "order-service", "aggregateId": "%s",
                 "recipientId": "%s", "payload": {"auctionId": "%s", "paidAt": "%s"}}
                """.formatted(UUID.randomUUID(), eventType, orderId, buyerId, auctionId,
                              paidAt.atZone(ZoneId.systemDefault()).toInstant());
    }

    private int outboxCount(String topic, UUID partitionKey) {
        entityManager.flush();
        return jdbcTemplate.queryForObject(
                "select count(*) from auction.outbox_event where topic = ? and partition_key = ?",
                Integer.class,
                topic,
                partitionKey.toString());
    }
}
