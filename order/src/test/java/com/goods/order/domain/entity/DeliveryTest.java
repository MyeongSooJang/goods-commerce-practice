package com.goods.order.domain.entity;

import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.enumtype.DeliveryStatus;
import com.goods.order.domain.enumtype.OrderItemStatus;
import com.goods.order.domain.enumtype.OrderStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static com.goods.order.OrderFixture.order;
import static com.goods.order.OrderFixture.product;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DeliveryTest {

    private static final UUID SELLER_ID = UUID.randomUUID();

    private final CourierCompany courier = new CourierCompany();
    private Order order;
    private Delivery firstDelivery;
    private Delivery secondDelivery;

    @BeforeEach
    void setUp() {
        order = order(UUID.randomUUID(), product(SELLER_ID, 1_000, 1), product(SELLER_ID, 2_000, 1));
        order.confirm();
        List<Delivery> deliveries = order.prepareDeliveries();
        firstDelivery = deliveries.getFirst();
        secondDelivery = deliveries.getLast();
    }

    @Test
    void 일부_상품만_발송하면_상품은_배송_중이고_주문은_일부_배송_중이다() {
        // when
        firstDelivery.ship(SELLER_ID, courier, "123");

        // then
        assertThat(firstDelivery.getStatus()).isEqualTo(DeliveryStatus.SHIPPED);
        assertThat(firstDelivery.getInvoiceNumber()).isEqualTo("123");
        assertThat(firstDelivery.getOrderItem().getStatus()).isEqualTo(OrderItemStatus.SHIPPING);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PARTIAL_SHIPPING);
    }

    @Test
    void 취소_처리_중인_상품은_발송할_수_없다() {
        // given
        firstDelivery.getOrderItem().startCancel(LocalDateTime.of(2026, 1, 1, 12, 0));

        // when & then
        assertThatThrownBy(() -> firstDelivery.ship(SELLER_ID, courier, "123"))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CANCELED_ITEM_NOT_SHIPPABLE);
    }

    @Test
    void 취소된_상품은_발송할_수_없다() {
        // given
        firstDelivery.getOrderItem().cancel(LocalDateTime.of(2026, 1, 1, 12, 0));

        // when & then
        assertThatThrownBy(() -> firstDelivery.ship(SELLER_ID, courier, "123"))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CANCELED_ITEM_NOT_SHIPPABLE);
    }

    @Test
    void 모든_상품을_발송하면_주문은_배송_중이다() {
        // given
        firstDelivery.ship(SELLER_ID, courier, "123");

        // when
        secondDelivery.ship(SELLER_ID, courier, "456");

        // then
        assertThat(order.getStatus()).isEqualTo(OrderStatus.SHIPPING);
    }

    @Test
    void 다른_판매자는_발송할_수_없다() {
        // when & then
        assertThatThrownBy(() -> firstDelivery.ship(UUID.randomUUID(), courier, "123"))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.ORDER_FORBIDDEN);
        assertThat(firstDelivery.getOrderItem().getStatus()).isEqualTo(OrderItemStatus.PREPARING);
    }

    @Test
    void 모든_배송이_끝나면_상품과_주문이_배송_완료가_된다() {
        // given
        firstDelivery.ship(SELLER_ID, courier, "123");
        secondDelivery.ship(SELLER_ID, courier, "456");
        firstDelivery.complete();

        // when
        secondDelivery.complete();

        // then
        assertThat(secondDelivery.getStatus()).isEqualTo(DeliveryStatus.DELIVERED);
        assertThat(secondDelivery.getOrderItem().getStatus()).isEqualTo(OrderItemStatus.DELIVERED);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.DELIVERED);
    }

    @Test
    void 발송하지_않은_배송은_완료할_수_없다() {
        // when & then
        assertThatThrownBy(firstDelivery::complete).isInstanceOf(IllegalStateException.class);
    }
}
