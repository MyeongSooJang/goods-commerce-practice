package com.goods.order.flow;

import com.goods.order.OrderFixture;
import com.goods.order.application.dto.ClaimItemCommand;
import com.goods.order.application.dto.OrderCancelCommand;
import com.goods.order.application.dto.OrderCancelResult;
import com.goods.order.application.service.DeliveryShipService;
import com.goods.order.application.service.OrderRefundService;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.RequesterType;
import com.goods.order.domain.repository.DeliveryRepository;
import com.goods.order.domain.repository.OrderRepository;
import com.goods.order.infrastructure.client.PaymentClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;

@SpringBootTest
class DeliveryShipCancelFlowTest {

    @Autowired private DeliveryShipService deliveryShipService;
    @Autowired private OrderRefundService orderRefundService;
    @Autowired private OrderRepository orderRepository;
    @Autowired private DeliveryRepository deliveryRepository;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private JdbcTemplate jdbcTemplate;
    @MockitoBean private PaymentClient paymentClient;

    private final UUID buyerId = UUID.randomUUID();
    private final UUID sellerId = UUID.randomUUID();
    private final String courierName = "테스트택배-" + sellerId;

    private UUID orderId;
    private UUID orderItemId;
    private UUID deliveryId;

    @BeforeEach
    void setUp() {
        Order order = OrderFixture.order(buyerId, OrderFixture.product(sellerId, 10_000, 1));
        orderId = order.getOrderId();
        orderItemId = order.getItems().getFirst().getOrderItemId();
        transactionTemplate.executeWithoutResult(status -> {
            Order saved = orderRepository.save(order);
            saved.confirm();
            deliveryRepository.saveAll(saved.prepareDeliveries());
        });
        deliveryId = jdbcTemplate.queryForObject(
                "SELECT delivery_id FROM order_service.deliveries WHERE order_item_id = ?", UUID.class, orderItemId);
        jdbcTemplate.update("INSERT INTO order_service.couriers (code, name, active) VALUES (?, ?, true)",
                sellerId.toString().substring(0, 20), courierName);
    }

    @Test
    void 취소가_주문을_잠근_동안_들어온_발송은_기다렸다가_거절된다() {
        // when
        CompletableFuture<Void> shipping = transactionTemplate.execute(status -> {
            Order locked = orderRepository.findByOrderIdForUpdate(orderId).orElseThrow();
            CompletableFuture<Void> waiting = CompletableFuture.runAsync(this::ship);
            assertThatThrownBy(() -> waiting.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
            locked.getItems().getFirst().startCancel(LocalDateTime.now());
            return waiting;
        });

        // then
        assertThatThrownBy(() -> shipping.get(5, TimeUnit.SECONDS))
                .cause()
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CANCELED_ITEM_NOT_SHIPPABLE);
        assertThat(deliveryStatus()).isEqualTo("PREPARING");
        assertThat(itemStatus()).isEqualTo("CANCEL_PROCESSING");
    }

    @Test
    void 발송이_먼저_주문을_잠그면_뒤의_취소는_기다렸다가_거절된다() {
        // when
        CompletableFuture<OrderCancelResult> cancellation = transactionTemplate.execute(status -> {
            ship();
            CompletableFuture<OrderCancelResult> waiting = CompletableFuture.supplyAsync(this::cancel);
            assertThatThrownBy(() -> waiting.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
            return waiting;
        });

        // then
        assertThatThrownBy(() -> cancellation.get(5, TimeUnit.SECONDS))
                .cause()
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.ORDER_ITEM_NOT_CLAIMABLE);
        assertThat(itemStatus()).isEqualTo("SHIPPING");
        verifyNoInteractions(paymentClient);
    }

    private void ship() {
        deliveryShipService.startShip(deliveryId, sellerId, courierName, "123");
    }

    private OrderCancelResult cancel() {
        return orderRefundService.cancelOrder(orderId, buyerId,
                new OrderCancelCommand(List.of(new ClaimItemCommand(orderItemId, "단순 변심", null)), RequesterType.BUYER, null));
    }

    private String itemStatus() {
        return jdbcTemplate.queryForObject(
                "SELECT order_item_status FROM order_service.order_items WHERE order_item_id = ?", String.class, orderItemId);
    }

    private String deliveryStatus() {
        return jdbcTemplate.queryForObject(
                "SELECT delivery_status FROM order_service.deliveries WHERE delivery_id = ?", String.class, deliveryId);
    }
}
