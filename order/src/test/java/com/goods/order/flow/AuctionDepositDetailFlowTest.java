package com.goods.order.flow;

import com.goods.common.event.contract.EventEnvelope;
import com.goods.order.application.dto.ClaimItemCommand;
import com.goods.order.application.dto.OrderCancelCommand;
import com.goods.order.application.dto.OrderDetailResult;
import com.goods.order.application.dto.OrderItemDetailResult;
import com.goods.order.application.dto.ReturnInspectCommand;
import com.goods.order.application.service.OrderRefundService;
import com.goods.order.application.service.OrderSearchService;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.entity.OrderItem;
import com.goods.order.domain.entity.ReturnRequest;
import com.goods.order.domain.enumtype.InspectionResult;
import com.goods.order.domain.enumtype.OrderType;
import com.goods.order.domain.enumtype.RequesterType;
import com.goods.order.domain.repository.DeliveryRepository;
import com.goods.order.domain.repository.OrderRepository;
import com.goods.order.infrastructure.client.PaymentClient;
import com.goods.order.infrastructure.kafka.consumer.AuctionEventConsumer;
import com.goods.order.infrastructure.kafka.event.AuctionWonEvent;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.UUID;

import static com.goods.order.OrderFixture.order;
import static com.goods.order.OrderFixture.product;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@SpringBootTest
@Transactional
class AuctionDepositDetailFlowTest {

    @Autowired private AuctionEventConsumer auctionEventConsumer;
    @Autowired private OrderRepository orderRepository;
    @Autowired private DeliveryRepository deliveryRepository;
    @Autowired private OrderSearchService orderSearchService;
    @Autowired private OrderRefundService orderRefundService;
    @Autowired private EntityManager entityManager;
    @Autowired private JsonMapper jsonMapper;
    @MockitoBean private PaymentClient paymentClient;

    private final UUID auctionId = UUID.randomUUID();
    private final UUID buyerId = UUID.randomUUID();
    private final UUID sellerId = UUID.randomUUID();

    @Test
    void 일위_낙찰_주문의_상세에는_낙찰가와_결제_금액의_차이가_보증금으로_담긴다() {
        // given
        auctionEventConsumer.consumeWon(message("AUCTION_WON", "\"finalPrice\": 110000, \"orderPrice\": 99000"));

        // when
        OrderDetailResult detail = findAuctionOrderDetail();

        // then
        assertThat(detail.orderType()).isEqualTo(OrderType.AUCTION);
        assertThat(detail.auctionDepositAmount()).isEqualTo(11_000L);
        assertThat(detail.totalPrice()).isEqualByComparingTo("99000");
    }

    @Test
    void 이위_승계_주문의_보증금은_0이다() {
        // given
        auctionEventConsumer.consumeSecondWon(
                message("AUCTION_SECOND_WON", "\"finalPrice\": 95000, \"orderPrice\": 95000"));

        // when
        OrderDetailResult detail = findAuctionOrderDetail();

        // then
        assertThat(detail.auctionDepositAmount()).isZero();
    }

    @Test
    void 낙찰가가_없는_메시지로도_주문을_만들고_보증금은_모르는_값으로_둔다() {
        // given
        auctionEventConsumer.consumeWon(message("AUCTION_WON", "\"orderPrice\": 99000"));

        // when
        OrderDetailResult detail = findAuctionOrderDetail();

        // then
        assertThat(detail.totalPrice()).isEqualByComparingTo("99000");
        assertThat(detail.auctionDepositAmount()).isNull();
    }

    @Test
    void 일반_주문의_상세에는_보증금이_없다() {
        // given
        Order order = orderRepository.save(order(buyerId, product(sellerId, 1_000, 1)));

        // when
        OrderDetailResult detail = orderSearchService.findOrderDetail(order.getOrderId(), buyerId);

        // then
        assertThat(detail.orderType()).isEqualTo(OrderType.NORMAL);
        assertThat(detail.auctionDepositAmount()).isNull();
    }

    @Test
    void 반품이_거절된_상품에만_상세에_거절_사유가_담긴다() {
        // given
        Order order = saveDeliveredOrder();
        OrderItem rejectedItem = order.getItems().getFirst();
        rejectReturn(rejectedItem, "사용 흔적");
        entityManager.flush();
        entityManager.clear();

        // when
        OrderDetailResult detail = orderSearchService.findOrderDetail(order.getOrderId(), buyerId);

        // then
        assertThat(detail.items())
                .extracting(OrderItemDetailResult::orderItemId, OrderItemDetailResult::returnRejectReason)
                .containsExactlyInAnyOrder(
                        tuple(rejectedItem.getOrderItemId(), "사용 흔적"),
                        tuple(order.getItems().getLast().getOrderItemId(), null));
    }

    private OrderDetailResult findAuctionOrderDetail() {
        entityManager.flush();
        entityManager.clear();
        Order order = orderRepository.findAllByAuctionIdForUpdate(auctionId).getFirst();
        return orderSearchService.findOrderDetail(order.getOrderId(), buyerId);
    }

    private Order saveDeliveredOrder() {
        Order order = orderRepository.save(order(buyerId, product(sellerId, 1_000, 1), product(sellerId, 2_000, 1)));
        order.confirm();
        deliveryRepository.saveAll(order.prepareDeliveries());
        order.getItems().forEach(OrderItem::startShip);
        order.getItems().forEach(OrderItem::deliver);
        return order;
    }

    private void rejectReturn(OrderItem orderItem, String rejectReason) {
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
        orderRefundService.inspectReturn(
                returnRequest.getReturnRequestId(),
                sellerId,
                new ReturnInspectCommand(InspectionResult.FAIL, null, rejectReason)
        );
    }

    private EventEnvelope<AuctionWonEvent> message(String eventType, String prices) {
        String message = """
                {"eventId": "%s", "eventType": "%s", "aggregateId": "%s", "recipientId": "%s",
                 "payload": {"auctionTitle": "낙찰 상품", %s,
                             "productId": "%s", "sellerId": "%s", "paymentDueAt": "2099-01-01T12:00:00"}}
                """.formatted(UUID.randomUUID(), eventType, auctionId, buyerId, prices, UUID.randomUUID(), sellerId);
        return jsonMapper.readValue(message, new TypeReference<>() {});
    }
}
