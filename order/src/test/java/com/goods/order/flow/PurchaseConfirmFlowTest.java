package com.goods.order.flow;

import com.goods.order.application.dto.ClaimItemCommand;
import com.goods.order.application.dto.OrderCancelCommand;
import com.goods.order.application.dto.ReturnInspectCommand;
import com.goods.order.application.service.OrderAutoConfirmScheduler;
import com.goods.order.application.service.OrderConfirmService;
import com.goods.order.application.service.OrderRefundService;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.entity.OrderItem;
import com.goods.order.domain.entity.ReturnRequest;
import com.goods.order.domain.enumtype.InspectionResult;
import com.goods.order.domain.enumtype.OrderStatus;
import com.goods.order.domain.enumtype.RequesterType;
import com.goods.order.domain.enumtype.ResponsibilityType;
import com.goods.order.domain.model.OrderProduct;
import com.goods.order.domain.repository.DeliveryRepository;
import com.goods.order.domain.repository.OrderRepository;
import com.goods.order.infrastructure.client.PaymentClient;
import com.goods.order.infrastructure.client.dto.response.PaymentRefundResultResponse;
import com.goods.order.presentation.dto.response.ApiResponse;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static com.goods.order.OrderFixture.order;
import static com.goods.order.OrderFixture.product;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

@SpringBootTest
@Transactional
class PurchaseConfirmFlowTest {

    @Autowired private OrderConfirmService orderConfirmService;
    @Autowired private OrderAutoConfirmScheduler orderAutoConfirmScheduler;
    @Autowired private OrderRefundService orderRefundService;
    @Autowired private OrderRepository orderRepository;
    @Autowired private DeliveryRepository deliveryRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbcTemplate;
    @MockitoBean private PaymentClient paymentClient;

    private UUID buyerId;
    private UUID sellerId;
    private UUID returnSellerId;

    @BeforeEach
    void setUp() {
        buyerId = UUID.randomUUID();
        sellerId = UUID.randomUUID();
        returnSellerId = UUID.randomUUID();
    }

    @Test
    void 반품_중에_주문을_확정하면_반품_중인_판매자에게는_알리지_않는다() {
        // given
        Order order = saveDeliveredOrder(product(sellerId, 1_000, 1), product(returnSellerId, 2_000, 1));
        requestReturn(order.getItems().getLast());

        // when
        orderConfirmService.confirm(order.getOrderId(), buyerId);

        // then
        assertThat(confirmedEvents(order)).containsExactly(sellerId + ":MANUAL");
    }

    @Test
    void 먼저_확정한_상품이_있으면_남은_반품이_환불될_때_알린다() {
        // given
        Order order = saveDeliveredOrder(product(returnSellerId, 1_000, 1), product(returnSellerId, 2_000, 1));
        ReturnRequest returnRequest = requestReturn(order.getItems().getLast());
        orderConfirmService.confirmItem(order.getOrderId(), order.getItems().getFirst().getOrderItemId(), buyerId);
        List<String> eventsBeforeRefund = confirmedEvents(order);

        // when
        inspect(returnRequest, InspectionResult.PASS);

        // then
        assertThat(eventsBeforeRefund).isEmpty();
        assertThat(confirmedEvents(order)).containsExactly(returnSellerId + ":MANUAL");
        assertThat(order.getStatus()).isEqualTo(OrderStatus.COMPLETED);
    }

    @Test
    void 상품이_모두_반품된_판매자에게는_알리지_않는다() {
        // given
        Order order = saveDeliveredOrder(product(sellerId, 1_000, 1), product(returnSellerId, 2_000, 1));
        inspect(requestReturn(order.getItems().getLast()), InspectionResult.PASS);

        // when
        orderConfirmService.confirm(order.getOrderId(), buyerId);

        // then
        assertThat(confirmedEvents(order)).containsExactly(sellerId + ":MANUAL");
    }

    @Test
    void 반품이_반려된_상품은_자동으로_확정될_때_알린다() {
        // given
        Order order = saveDeliveredOrder(product(sellerId, 1_000, 1), product(returnSellerId, 2_000, 1));
        ReturnRequest returnRequest = requestReturn(order.getItems().getLast());
        orderConfirmService.confirm(order.getOrderId(), buyerId);
        inspect(returnRequest, InspectionResult.FAIL);
        passDays(order, 8);

        // when
        orderAutoConfirmScheduler.autoConfirm();

        // then
        assertThat(confirmedEvents(order)).containsExactlyInAnyOrder(sellerId + ":MANUAL", returnSellerId + ":AUTO");
    }

    @Test
    void 배송이_끝나고_7일이_지난_주문은_자동으로_확정하고_한_번만_알린다() {
        // given
        Order order = saveDeliveredOrder(product(sellerId, 1_000, 1));
        passDays(order, 8);

        // when
        orderAutoConfirmScheduler.autoConfirm();
        orderAutoConfirmScheduler.autoConfirm();

        // then
        assertThat(confirmedEvents(order)).containsExactly(sellerId + ":AUTO");
    }

    @Test
    void 경매_주문의_구매확정_알림에는_경매_ID와_구매자가_담긴다() {
        // given
        UUID auctionId = UUID.randomUUID();
        Order order = saveDeliveredAuctionOrder(auctionId);

        // when
        orderConfirmService.confirm(order.getOrderId(), buyerId);

        // then
        assertThat(confirmedAuctionBuyers(order)).containsExactly(auctionId + ":" + buyerId);
    }

    @Test
    void 일반_주문의_구매확정_알림에는_경매_ID가_없고_구매자만_담긴다() {
        // given
        Order order = saveDeliveredOrder(product(sellerId, 1_000, 1));

        // when
        orderConfirmService.confirm(order.getOrderId(), buyerId);

        // then
        assertThat(confirmedAuctionBuyers(order)).containsExactly("none:" + buyerId);
    }

    private Order saveDeliveredAuctionOrder(UUID auctionId) {
        Order order = Order.createForAuction(UUID.randomUUID().toString().substring(0, 14),
                                             auctionId,
                                             buyerId,
                                             "경매 상품",
                                             null,
                                             LocalDateTime.now().plusDays(1));
        order.addItem(UUID.randomUUID(), sellerId, "경매 상품", BigDecimal.valueOf(1_000), 1, null);
        order.acceptWin("주소", "상세", "12345", "수령인", "01000000000", LocalDateTime.now());
        return deliver(orderRepository.save(order));
    }

    private List<String> confirmedAuctionBuyers(Order order) {
        entityManager.flush();
        return jdbcTemplate.queryForList(
                """
                SELECT COALESCE(payload::json -> 'payload' ->> 'auctionId', 'none') || ':' || (payload::json -> 'payload' ->> 'buyerMemberId')
                FROM order_service.outbox_events
                WHERE topic = 'order.purchase-confirmed' AND payload LIKE ?
                """,
                String.class,
                "%" + order.getOrderId() + "%"
        );
    }

    private Order saveDeliveredOrder(OrderProduct... products) {
        return deliver(orderRepository.save(order(buyerId, products)));
    }

    private Order deliver(Order order) {
        order.confirm();
        deliveryRepository.saveAll(order.prepareDeliveries());
        order.getItems().forEach(OrderItem::startShip);
        order.getItems().forEach(OrderItem::deliver);
        return order;
    }

    private ReturnRequest requestReturn(OrderItem orderItem) {
        orderRefundService.cancelOrder(
                orderItem.getOrder().getOrderId(),
                buyerId,
                new OrderCancelCommand(
                        List.of(new ClaimItemCommand(orderItem.getOrderItemId(), "단순 변심", null)),
                        RequesterType.BUYER,
                        null
                )
        );
        ReturnRequest returnRequest = entityManager
                .createQuery("select r from ReturnRequest r where r.orderItem = :orderItem", ReturnRequest.class)
                .setParameter("orderItem", orderItem)
                .getSingleResult();
        returnRequest.receive();
        return returnRequest;
    }

    private void inspect(ReturnRequest returnRequest, InspectionResult result) {
        given(paymentClient.requestSellerRefund(any())).willReturn(ApiResponse.success(new PaymentRefundResultResponse(
                returnRequest.getOrderItem().getOrder().getOrderId(),
                BigDecimal.valueOf(2_000),
                "SUCCEEDED",
                LocalDateTime.of(2026, 1, 1, 12, 0)
        )));
        orderRefundService.inspectReturn(
                returnRequest.getReturnRequestId(),
                returnSellerId,
                new ReturnInspectCommand(result, ResponsibilityType.SELLER, "사용 흔적")
        );
    }

    private void passDays(Order order, int days) {
        entityManager.flush();
        jdbcTemplate.update(
                "UPDATE order_service.orders SET delivered_at = ? WHERE order_id = ?",
                LocalDateTime.now().minusDays(days),
                order.getOrderId()
        );
        entityManager.clear();
    }

    private List<String> confirmedEvents(Order order) {
        entityManager.flush();
        return jdbcTemplate.queryForList(
                """
                SELECT (payload::json -> 'payload' ->> 'sellerMemberId') || ':' || (payload::json -> 'payload' ->> 'confirmationType')
                FROM order_service.outbox_events
                WHERE topic = 'order.purchase-confirmed' AND payload LIKE ?
                """,
                String.class,
                "%" + order.getOrderId() + "%"
        );
    }
}
