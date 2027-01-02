package com.goods.order.refund;

import com.goods.common.security.auth.constant.AuthHeaders;
import com.goods.common.security.auth.enumtype.MemberRole;
import com.goods.common.security.auth.resolver.CurrentMemberArgumentResolver;
import com.goods.order.OrderFixture;
import com.goods.order.common.exception.GlobalExceptionHandler;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.repository.DeliveryRepository;
import com.goods.order.domain.repository.OrderRepository;
import com.goods.order.infrastructure.client.PaymentClient;
import com.goods.order.infrastructure.client.dto.response.PaymentRefundResultResponse;
import com.goods.order.presentation.controller.OrderController;
import com.goods.order.presentation.dto.response.ApiResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class AuctionDepositForfeitAcknowledgeFlowTest {

    @Autowired private OrderController orderController;
    @Autowired private OrderRepository orderRepository;
    @Autowired private DeliveryRepository deliveryRepository;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JdbcTemplate jdbcTemplate;
    @MockitoBean private PaymentClient paymentClient;

    private final UUID buyerId = UUID.randomUUID();
    private final UUID sellerId = UUID.randomUUID();

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(orderController)
                .setCustomArgumentResolvers(new CurrentMemberArgumentResolver())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @ParameterizedTest(name = "낙찰가 {0}, 확인 값 {1}")
    @CsvSource(value = {
            "110000, null",
            "110000, false",
            "null, null",
            "null, false"
    }, nullValues = "null")
    void 보증금을_잃을_수_있는_발송_전_취소는_확인하지_않으면_409이고_아무것도_바꾸지_않는다(BigDecimal finalPrice,
                                                                  Boolean acknowledged) throws Exception
    {
        // given
        Order order = saveConfirmed(auctionOrder(finalPrice));

        // when
        ResultActions response = cancel(order, acknowledged);

        // then
        response.andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("ORDER_409_4"));
        assertThat(statuses(order)).isEqualTo("CONFIRMED/PREPARING");
        assertThat(claimCount(order)).isZero();
        verifyNoInteractions(paymentClient);
    }

    @ParameterizedTest(name = "낙찰가 {0}")
    @CsvSource(value = {"110000", "null"}, nullValues = "null")
    void 보증금_몰수를_확인한_발송_전_취소는_진행한다(BigDecimal finalPrice) throws Exception {
        // given
        Order order = saveConfirmed(auctionOrder(finalPrice));

        // when
        ResultActions response = cancel(order, true);

        // then
        response.andExpect(status().isOk());
        assertThat(statuses(order)).isEqualTo("CANCELED/CANCELED");
        verify(paymentClient).requestRefund(any());
    }

    @Test
    void 보증금이_0인_이위_주문은_확인_값_없이_취소한다() throws Exception {
        // given
        Order order = saveConfirmed(auctionOrder(BigDecimal.valueOf(99_000)));

        // when
        ResultActions response = cancel(order, null);

        // then
        response.andExpect(status().isOk());
        assertThat(statuses(order)).isEqualTo("CANCELED/CANCELED");
    }

    @Test
    void 일반_주문은_요청에_확인_필드가_없어도_취소한다() throws Exception {
        // given
        Order order = saveConfirmed(OrderFixture.order(buyerId, OrderFixture.product(sellerId, 10_000, 1)));

        // when
        ResultActions response = cancel(order, null);

        // then
        response.andExpect(status().isOk());
        assertThat(statuses(order)).isEqualTo("CANCELED/CANCELED");
    }

    @Test
    void 보증금이_있는_주문도_반품만_신청하면_확인_값이_필요_없다() throws Exception {
        // given
        Order order = saveConfirmed(auctionOrder(BigDecimal.valueOf(110_000)));
        jdbcTemplate.update("UPDATE order_service.order_items SET order_item_status = 'DELIVERED' WHERE order_id = ?", order.getOrderId());
        jdbcTemplate.update("UPDATE order_service.orders SET order_status = 'DELIVERED' WHERE order_id = ?", order.getOrderId());

        // when
        ResultActions response = cancel(order, null);

        // then
        response.andExpect(status().isOk());
        assertThat(statuses(order)).isEqualTo("DELIVERED/RETURN_REQUESTED");
    }

    private Order auctionOrder(BigDecimal finalPrice) {
        BigDecimal orderPrice = BigDecimal.valueOf(99_000);
        Order order = Order.createForAuction(
                UUID.randomUUID().toString().substring(0, 14), UUID.randomUUID(), buyerId, "낙찰 상품", null, null);
        order.addItem(UUID.randomUUID(), sellerId, "낙찰 상품", orderPrice, 1, null);
        order.recordAuctionDeposit(finalPrice, orderPrice);
        return order;
    }

    private Order saveConfirmed(Order order) {
        transactionTemplate.executeWithoutResult(status -> {
            Order saved = orderRepository.save(order);
            saved.confirm();
            deliveryRepository.saveAll(saved.prepareDeliveries());
        });
        given(paymentClient.requestRefund(any())).willReturn(ApiResponse.success(new PaymentRefundResultResponse(
                order.getOrderId(), order.getTotalPrice(), "SUCCEEDED", LocalDateTime.of(2026, 1, 1, 12, 0))));
        return order;
    }

    private ResultActions cancel(Order order, Boolean acknowledged) throws Exception {
        String acknowledgement = acknowledged == null
                ? ""
                : ", \"auctionDepositForfeitAcknowledged\": " + acknowledged;
        String body = """
                {"items": [{"orderItemId": "%s", "reason": "단순 변심"}], "requesterType": "BUYER"%s}
                """.formatted(order.getItems().getFirst().getOrderItemId(), acknowledgement);
        return mockMvc.perform(post("/api/orders/{orderId}/cancel", order.getOrderId())
                .header(AuthHeaders.MEMBER_ID, buyerId.toString())
                .header(AuthHeaders.MEMBER_ROLE, MemberRole.USER.name())
                .header(AuthHeaders.SESSION_ID, UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private String statuses(Order order) {
        return jdbcTemplate.queryForObject(
                """
                SELECT o.order_status || '/' || i.order_item_status
                FROM order_service.orders o
                JOIN order_service.order_items i ON i.order_id = o.order_id
                WHERE o.order_id = ?
                """,
                String.class,
                order.getOrderId());
    }

    private Integer claimCount(Order order) {
        return jdbcTemplate.queryForObject(
                """
                SELECT count(*)
                FROM order_service.claims c
                JOIN order_service.order_items i ON i.order_item_id = c.order_item_id
                WHERE i.order_id = ?
                """,
                Integer.class,
                order.getOrderId());
    }
}
