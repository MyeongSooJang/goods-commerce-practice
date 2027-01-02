package com.goods.order.application.service;

import com.goods.order.application.dto.AuctionWinAcceptCommand;
import com.goods.order.application.port.OrderEventPort;
import com.goods.order.application.port.PaymentPort;
import com.goods.order.application.port.dto.response.PaymentResult;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Delivery;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.OrderStatus;
import com.goods.order.domain.enumtype.PaymentStatus;
import com.goods.order.domain.model.Money;
import com.goods.order.domain.repository.DeliveryRepository;
import com.goods.order.domain.repository.OrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class AuctionWinAcceptServiceTest {

    private static final UUID WINNER_ID = UUID.randomUUID();

    @Mock private OrderRepository orderRepository;
    @Mock private OrderEventPort orderEventPort;
    @Mock private PaymentPort paymentPort;
    @Mock private DeliveryRepository deliveryRepository;
    @InjectMocks private AuctionWinAcceptService auctionWinAcceptService;
    @Captor private ArgumentCaptor<List<Delivery>> deliveriesCaptor;

    private Order order;
    private AuctionWinAcceptCommand command;

    @BeforeEach
    void setUp() {
        order = Order.createForAuction("20260101000001", UUID.randomUUID(), WINNER_ID, "낙찰 상품", null, null);
        order.addItem(UUID.randomUUID(), UUID.randomUUID(), "낙찰 상품", new Money(1_000), 1, null);
        command = new AuctionWinAcceptCommand(order.getOrderId(), "주소", "상세", "12345", "수령인", "01000000000");
        given(orderRepository.findByOrderIdAndBuyerIdForUpdate(order.getOrderId(), WINNER_ID)).willReturn(Optional.of(order));
    }

    @Test
    void 예치금으로_낙찰을_수락하면_주문이_확정되고_배송이_만들어진다() {
        // given
        givenPaymentStatus(PaymentStatus.SUCCESS);

        // when
        auctionWinAcceptService.acceptWinByDeposit(WINNER_ID, command);

        // then
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(order.getAddress()).isEqualTo("주소");
        verify(deliveryRepository).saveAll(deliveriesCaptor.capture());
        assertThat(deliveriesCaptor.getValue()).extracting(Delivery::getOrderItem).containsExactlyElementsOf(order.getItems());
        verify(orderEventPort).announceOrderConfirmed(eq(order), any(Instant.class));
    }

    @Test
    void 예치금_결제에_실패하면_주문은_결제_대기로_남고_재고를_되돌리는_알림을_보내지_않는다() {
        // given
        givenPaymentStatus(PaymentStatus.FAILED);

        // when & then
        assertThatThrownBy(() -> auctionWinAcceptService.acceptWinByDeposit(WINNER_ID, command))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.PAYMENT_FAILED);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CREATED);
        verifyNoInteractions(deliveryRepository, orderEventPort);
    }

    @Test
    void 카드로_낙찰을_수락하면_배송지만_정하고_결제를_기다린다() {
        // when
        auctionWinAcceptService.acceptWinByPg(WINNER_ID, command);

        // then
        assertThat(order.getAddress()).isEqualTo("주소");
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CREATED);
        verifyNoInteractions(paymentPort, deliveryRepository, orderEventPort);
    }

    private void givenPaymentStatus(PaymentStatus status) {
        given(paymentPort.requestPayment(any()))
                .willReturn(new PaymentResult(order.getOrderId(), order.getTotalPrice().amount(), status, null));
    }
}
