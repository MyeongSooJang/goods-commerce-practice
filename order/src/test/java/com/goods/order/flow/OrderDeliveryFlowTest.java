package com.goods.order.flow;

import com.goods.order.application.service.DeliveryCompleteService;
import com.goods.order.application.service.DeliveryShipService;
import com.goods.order.application.service.OrderConfirmService;
import com.goods.order.application.service.OrderSearchService;
import com.goods.order.domain.entity.Delivery;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.OrderStatus;
import com.goods.order.domain.repository.DeliveryRepository;
import com.goods.order.domain.repository.OrderRepository;
import com.goods.order.infrastructure.client.PaymentClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static com.goods.order.OrderFixture.order;
import static com.goods.order.OrderFixture.product;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class OrderDeliveryFlowTest {

    @Autowired private OrderRepository orderRepository;
    @Autowired private DeliveryRepository deliveryRepository;
    @Autowired private OrderSearchService orderSearchService;
    @Autowired private OrderConfirmService orderConfirmService;
    @Autowired private DeliveryShipService deliveryShipService;
    @Autowired private DeliveryCompleteService deliveryCompleteService;
    @Autowired private JdbcTemplate jdbcTemplate;
    @MockitoBean private PaymentClient paymentClient;

    private UUID buyerId;
    private UUID sellerId;

    @BeforeEach
    void setUp() {
        buyerId = UUID.randomUUID();
        sellerId = UUID.randomUUID();
    }

    @Test
    void 발송하고_배송이_끝난_주문을_확정하면_주문이_완료되고_판매자에게_구매_확정을_알린다() {
        // given
        Order order = saveOrder();
        order.confirm();
        deliveryRepository.saveAll(order.prepareDeliveries());
        Delivery delivery = deliveryRepository.findByOrderItemId(order.getItems().getFirst().getOrderItemId()).orElseThrow();
        String courierName = "테스트택배-" + sellerId;
        jdbcTemplate.update("INSERT INTO order_service.couriers (code, name, active) VALUES (?, ?, true)",
                sellerId.toString().substring(0, 20), courierName);

        // when
        deliveryShipService.startShip(delivery.getDeliveryId(), sellerId, courierName, "123");
        deliveryCompleteService.complete(delivery.getDeliveryId());
        orderConfirmService.confirm(order.getOrderId(), buyerId);

        // then
        assertThat(order.getStatus()).isEqualTo(OrderStatus.COMPLETED);
        assertThat(orderSearchService.hasActiveOrder(buyerId)).isFalse();
        assertThat(purchaseConfirmedPayloads(order)).singleElement().asString().contains(sellerId.toString());
    }

    @Test
    void 결제한_주문이_남아_있으면_진행_중인_주문이_있다() {
        // given
        saveOrder().confirm();

        // when & then
        assertThat(orderSearchService.hasActiveOrder(buyerId)).isTrue();
    }

    @Test
    void 결제하지_않은_일반_주문은_진행_중으로_보지_않는다() {
        // given
        saveOrder();

        // when & then
        assertThat(orderSearchService.hasActiveOrder(buyerId)).isFalse();
    }

    @Test
    void 결제하지_않은_낙찰_주문은_진행_중으로_본다() {
        // given
        orderRepository.save(Order.createForAuction(
                buyerId.toString().substring(0, 14), UUID.randomUUID(), buyerId, "낙찰 상품", null, null));

        // when & then
        assertThat(orderSearchService.hasActiveOrder(buyerId)).isTrue();
    }

    private List<String> purchaseConfirmedPayloads(Order order) {
        return jdbcTemplate.queryForList(
                "SELECT payload FROM order_service.outbox_events WHERE topic = 'order.purchase-confirmed' AND payload LIKE ?",
                String.class,
                "%" + order.getOrderId() + "%"
        );
    }

    private Order saveOrder() {
        return orderRepository.save(order(buyerId, product(sellerId, 1_000, 1)));
    }
}
