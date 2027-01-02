package com.goods.order.application.service;

import com.goods.order.application.port.OrderEventPort;
import com.goods.order.domain.entity.Delivery;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.entity.OrderItem;
import com.goods.order.domain.enumtype.OrderItemStatus;
import com.goods.order.domain.enumtype.OrderStatus;
import com.goods.order.domain.repository.ClaimRepository;
import com.goods.order.domain.repository.DeliveryRepository;
import com.goods.order.domain.repository.OrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.goods.order.OrderFixture.order;
import static com.goods.order.OrderFixture.product;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class OrderPaymentServiceTest {

    private static final Instant PAID_AT = Instant.parse("2026-01-01T03:00:00Z");

    @Mock private OrderRepository orderRepository;
    @Mock private DeliveryRepository deliveryRepository;
    @Mock private ClaimRepository claimRepository;
    @Mock private OrderEventPort orderEventPort;
    @Mock private OrderRefundService orderRefundService;
    @Spy private TransactionTemplate transactionTemplate = new TransactionTemplate(mock(PlatformTransactionManager.class));
    @InjectMocks private OrderPaymentService orderPaymentService;
    @Captor private ArgumentCaptor<List<Delivery>> deliveriesCaptor;

    private Order order;

    @BeforeEach
    void setUp() {
        order = order(UUID.randomUUID(), product(UUID.randomUUID(), 1_000, 1));
        given(orderRepository.findByOrderIdForUpdate(order.getOrderId())).willReturn(Optional.of(order));
    }

    @Test
    void 카드_결제에_성공하면_주문을_확정하고_상품마다_배송을_만든다() {
        // when
        orderPaymentService.applyPaymentResult(order.getOrderId(), "SUCCESS", PAID_AT, PAID_AT);

        // then
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        verify(deliveryRepository).saveAll(deliveriesCaptor.capture());
        assertThat(deliveriesCaptor.getValue()).extracting(Delivery::getOrderItem).containsExactlyElementsOf(order.getItems());
        verify(orderEventPort).announceOrderConfirmed(order, PAID_AT);
    }

    @Test
    void 이미_확정한_주문의_성공_결과를_다시_받으면_배송을_또_만들지_않는다() {
        // given
        order.confirm();

        // when
        orderPaymentService.applyPaymentResult(order.getOrderId(), "SUCCESS", PAID_AT, PAID_AT);

        // then
        verifyNoInteractions(deliveryRepository, orderEventPort, orderRefundService);
    }

    @Test
    void 카드_결제에_실패하면_주문을_취소하고_실패를_알린다() {
        // when
        orderPaymentService.applyPaymentResult(order.getOrderId(), "FAILED", null, PAID_AT);

        // then
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELED);
        assertThat(order.getItems()).extracting(OrderItem::getStatus).containsOnly(OrderItemStatus.CANCELED);
        verify(orderEventPort).announcePaymentFailed(order);
        verifyNoInteractions(deliveryRepository);
    }

    @Test
    void 결제_실패_결과를_두_번_받아도_실패를_한_번만_알린다() {
        // when
        orderPaymentService.applyPaymentResult(order.getOrderId(), "FAILED", null, PAID_AT);
        orderPaymentService.applyPaymentResult(order.getOrderId(), "FAILED", null, PAID_AT);

        // then
        verify(orderEventPort, times(1)).announcePaymentFailed(order);
    }

    @Test
    void 이미_결제된_주문은_늦게_온_실패_결과로_취소되지_않는다() {
        // given
        order.confirm();

        // when
        orderPaymentService.applyPaymentResult(order.getOrderId(), "FAILED", null, PAID_AT);

        // then
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        verifyNoInteractions(orderEventPort);
    }

    @Test
    void 낙찰_주문은_카드_결제에_실패한_뒤_다시_성공하면_확정된다() {
        // given
        Order auctionOrder = Order.createForAuction("20260101000001",
                                                    UUID.randomUUID(),
                                                    UUID.randomUUID(),
                                                    "낙찰 상품",
                                                    null,
                                                    null);
        given(orderRepository.findByOrderIdForUpdate(order.getOrderId())).willReturn(Optional.of(auctionOrder));
        orderPaymentService.applyPaymentResult(order.getOrderId(), "FAILED", null, PAID_AT);
        verifyNoInteractions(orderEventPort);

        // when
        orderPaymentService.applyPaymentResult(order.getOrderId(), "SUCCESS", PAID_AT, PAID_AT);

        // then
        assertThat(auctionOrder.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        verify(orderEventPort).announceOrderConfirmed(auctionOrder, PAID_AT);
    }
}
