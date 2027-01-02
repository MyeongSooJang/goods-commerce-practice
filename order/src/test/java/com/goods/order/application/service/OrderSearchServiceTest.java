package com.goods.order.application.service;

import com.goods.order.application.dto.OrderDetailResult;
import com.goods.order.application.dto.OrderListItemResult;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.OrderType;
import com.goods.order.domain.repository.ClaimRepository;
import com.goods.order.domain.repository.DeliveryRepository;
import com.goods.order.domain.repository.OrderRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.goods.order.OrderFixture.order;
import static com.goods.order.OrderFixture.product;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderSearchServiceTest {

    private static final LocalDateTime DEFAULT_FROM = LocalDateTime.of(2000, 1, 1, 0, 0, 0);
    private static final LocalDateTime DEFAULT_TO = LocalDateTime.of(2999, 12, 31, 23, 59, 59);

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private DeliveryRepository deliveryRepository;

    @Mock
    private ClaimRepository claimRepository;

    @InjectMocks
    private OrderSearchService orderSearchService;

    @Test
    @DisplayName("회원 ID로 주문 목록을 조회하면 주문마다 목록 항목 하나로 바꾼 페이지를 반환한다")
    void 회원_주문_목록을_조회하면_주문마다_목록_항목_하나를_반환한다() {
        UUID memberId = UUID.randomUUID();
        Pageable pageable = PageRequest.of(0, 10);

        Order order1 = order(memberId, product(UUID.randomUUID(), 1_000, 1));
        Order order2 = order(memberId, product(UUID.randomUUID(), 1_000, 1));

        Page<Order> orderPage = new PageImpl<>(List.of(order1, order2), pageable, 2);

        when(orderRepository.findByBuyerIdAndOrderType(memberId, null, null, DEFAULT_FROM, DEFAULT_TO, pageable)).thenReturn(orderPage);

        Page<OrderListItemResult> result = orderSearchService.findByMemberId(memberId, null, null, null, null, pageable);

        assertThat(result).isNotNull();
        assertThat(result.getContent()).hasSize(2);
        assertThat(result.getTotalElements()).isEqualTo(2);
    }

    @Test
    @DisplayName("회원 주문 목록이 없으면 빈 페이지를 반환한다")
    void 회원_주문이_없으면_빈_페이지를_반환한다() {
        UUID memberId = UUID.randomUUID();
        Pageable pageable = PageRequest.of(0, 10);

        when(orderRepository.findByBuyerIdAndOrderType(memberId, null, null, DEFAULT_FROM, DEFAULT_TO, pageable))
                .thenReturn(Page.empty(pageable));

        Page<OrderListItemResult> result = orderSearchService.findByMemberId(memberId, null, null, null, null, pageable);

        assertThat(result).isNotNull();
        assertThat(result.getContent()).isEmpty();
        assertThat(result.getTotalElements()).isZero();
    }

    @Test
    @DisplayName("orderType 필터로 조회하면 해당 타입의 주문만 반환한다")
    void 주문_유형을_지정하면_그_유형으로_조회한_주문만_반환한다() {
        UUID memberId = UUID.randomUUID();
        Pageable pageable = PageRequest.of(0, 10);

        Order order = order(memberId, product(UUID.randomUUID(), 1_000, 1));
        Page<Order> orderPage = new PageImpl<>(List.of(order), pageable, 1);

        when(orderRepository.findByBuyerIdAndOrderType(memberId, OrderType.AUCTION, null, DEFAULT_FROM, DEFAULT_TO, pageable)).thenReturn(orderPage);

        Page<OrderListItemResult> result = orderSearchService.findByMemberId(memberId, OrderType.AUCTION, null, null, null, pageable);

        assertThat(result.getContent()).hasSize(1);
    }

    @Test
    @DisplayName("keyword로 검색하면 해당 상품명을 포함한 주문만 반환한다")
    void 검색어를_지정하면_그_검색어로_조회한_주문만_반환한다() {
        UUID memberId = UUID.randomUUID();
        Pageable pageable = PageRequest.of(0, 10);

        Order order = order(memberId, product(UUID.randomUUID(), 1_000, 1));
        Page<Order> orderPage = new PageImpl<>(List.of(order), pageable, 1);

        when(orderRepository.findByBuyerIdAndOrderType(memberId, null, "닭갈비", DEFAULT_FROM, DEFAULT_TO, pageable)).thenReturn(orderPage);

        Page<OrderListItemResult> result = orderSearchService.findByMemberId(memberId, null, "닭갈비", null, null, pageable);

        assertThat(result.getContent()).hasSize(1);
    }

    @Nested
    @DisplayName("주문 상세 조회")
    class GetOrderDetail {

        @Test
        @DisplayName("주문이 존재하면 상세 정보를 반환한다")
        void 본인_주문이_있으면_그_주문의_상세를_반환한다() {
            UUID memberId = UUID.randomUUID();

            Order order = order(memberId, product(UUID.randomUUID(), 1_000, 1));
            UUID orderId = order.getOrderId();

            when(orderRepository.findByOrderIdAndBuyerId(orderId, memberId))
                    .thenReturn(Optional.of(order));

            OrderDetailResult result = orderSearchService.findOrderDetail(orderId, memberId);

            assertThat(result.orderId()).isEqualTo(orderId);
            assertThat(result.totalPrice()).isEqualTo(1_000);
            assertThat(result.items()).hasSize(1);
        }

        @Test
        @DisplayName("주문이 없으면 ORDER_NOT_FOUND 예외가 발생한다")
        void getOrderDetail_fail_when_order_not_found() {
            UUID orderId = UUID.randomUUID();
            UUID memberId = UUID.randomUUID();

            when(orderRepository.findByOrderIdAndBuyerId(orderId, memberId))
                    .thenReturn(Optional.empty());

            assertThatThrownBy(() -> orderSearchService.findOrderDetail(orderId, memberId))
                    .isInstanceOf(CustomException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.ORDER_NOT_FOUND);

            verify(orderRepository).findByOrderIdAndBuyerId(orderId, memberId);
        }
    }
}
