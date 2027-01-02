package com.goods.order.application.service;

import com.goods.order.application.dto.OrderCreateCommand;
import com.goods.order.application.dto.OrderItemCreateCommand;
import com.goods.order.application.port.OrderEventPort;
import com.goods.order.application.port.PaymentPort;
import com.goods.order.application.port.ProductPort;
import com.goods.order.application.port.dto.request.PaymentRequest;
import com.goods.order.application.port.dto.request.ProductStockDeductRequest;
import com.goods.order.application.port.dto.response.PaymentResult;
import com.goods.order.application.port.dto.response.ProductInfo;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Delivery;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.OrderStatus;
import com.goods.order.domain.enumtype.PaymentStatus;
import com.goods.order.domain.enumtype.ProductOrderStatus;
import com.goods.order.domain.repository.DeliveryRepository;
import com.goods.order.domain.repository.OrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderCreateServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private ProductPort productPort;

    @Mock
    private PaymentPort paymentPort;

    @Mock
    private DeliveryRepository deliveryRepository;

    @Mock
    private OrderEventPort orderEventPort;

    @Mock
    private OrderNumberGenerator orderNumberGenerator;

    @InjectMocks
    private OrderCreateService orderCreateService;

    @Captor
    private ArgumentCaptor<List<Delivery>> deliveriesCaptor;

    private UUID memberId;
    private UUID productId1;
    private UUID productId2;
    private UUID sellerId1;
    private UUID sellerId2;

    @BeforeEach
    void setUp() {
        memberId = UUID.randomUUID();
        productId1 = UUID.randomUUID();
        productId2 = UUID.randomUUID();
        sellerId1 = UUID.randomUUID();
        sellerId2 = UUID.randomUUID();
        lenient().when(orderNumberGenerator.generateUnique()).thenReturn("240101000001");
    }

    @Nested
    @DisplayName("예치금 결제 주문 생성")
    class CreateByDeposit {

        @Test
        @DisplayName("주문 항목이 비어있으면 예외가 발생한다")
        void 주문_항목이_비어있으면_INVALID_INPUT_VALUE_예외가_나고_상품_재고를_건드리지_않는다() {
            OrderCreateCommand command = new OrderCreateCommand(
                    "서울시 강남구",
                    "101동 101호",
                    "12345",
                    "홍길동",
                    "01012345678",
                    List.of()
            );

            assertThatThrownBy(() -> orderCreateService.createByDeposit(memberId, command))
                    .isInstanceOf(CustomException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.INVALID_INPUT_VALUE);

            verifyNoInteractions(productPort, paymentPort, deliveryRepository, orderRepository);
        }

        @Test
        @DisplayName("중복 상품 요청이면 예외가 발생한다")
        void 같은_상품을_두_번_담으면_DUPLICATE_PRODUCT_REQUEST_예외가_나고_주문이_저장되지_않는다() {
            OrderCreateCommand command = new OrderCreateCommand(
                    "서울시 강남구",
                    "101동 101호",
                    "12345",
                    "홍길동",
                    "01012345678",
                    List.of(
                            new OrderItemCreateCommand(productId1, 1),
                            new OrderItemCreateCommand(productId1, 2)
                    )
            );

            assertThatThrownBy(() -> orderCreateService.createByDeposit(memberId, command))
                    .isInstanceOf(CustomException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.DUPLICATE_PRODUCT_REQUEST);

            verifyNoInteractions(productPort, paymentPort, deliveryRepository, orderRepository);
        }

        @Test
        @DisplayName("조회된 상품 수가 요청 상품 수와 다르면 PRODUCT_NOT_FOUND 예외가 발생한다")
        void 없는_상품이_섞여_있으면_PRODUCT_NOT_FOUND_예외가_나고_주문이_저장되지_않는다() {
            OrderCreateCommand command = new OrderCreateCommand(
                    "서울시 강남구",
                    "101동 101호",
                    "12345",
                    "홍길동",
                    "01012345678",
                    List.of(
                            new OrderItemCreateCommand(productId1, 1),
                            new OrderItemCreateCommand(productId2, 2)
                    )
            );

            when(productPort.deductStock(anyList()))
                    .thenReturn(List.of(productInfo(productId1, sellerId1, ProductOrderStatus.ORDERABLE, BigDecimal.valueOf(1000))));

            assertThatThrownBy(() -> orderCreateService.createByDeposit(memberId, command))
                    .isInstanceOf(CustomException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.PRODUCT_NOT_FOUND);

            verifyNoInteractions(paymentPort, deliveryRepository);
            verify(orderRepository, never()).save(any(Order.class));
        }

        @Test
        @DisplayName("재고 부족 상품이 포함되면 INSUFFICIENT_STOCK 예외가 발생한다")
        void 재고가_부족한_상품이_있으면_INSUFFICIENT_STOCK_예외가_나고_주문이_저장되지_않는다() {
            OrderCreateCommand command = new OrderCreateCommand(
                    "서울시 강남구",
                    "101동 101호",
                    "12345",
                    "홍길동",
                    "01012345678",
                    List.of(
                            new OrderItemCreateCommand(productId1, 1)
                    )
            );

            when(productPort.deductStock(anyList()))
                    .thenReturn(List.of(productInfo(productId1, sellerId1, ProductOrderStatus.INSUFFICIENT_STOCK, BigDecimal.valueOf(1000))));

            assertThatThrownBy(() -> orderCreateService.createByDeposit(memberId, command))
                    .isInstanceOf(CustomException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.INSUFFICIENT_STOCK);

            verify(orderRepository, never()).save(any(Order.class));
            verifyNoInteractions(paymentPort, deliveryRepository);
        }

        @Test
        @DisplayName("판매 불가 상품이 포함되면 PRODUCT_NOT_ORDERABLE 예외가 발생한다")
        void 판매하지_않는_상품이_있으면_PRODUCT_NOT_ORDERABLE_예외가_나고_주문이_저장되지_않는다() {
            OrderCreateCommand command = new OrderCreateCommand(
                    "서울시 강남구",
                    "101동 101호",
                    "12345",
                    "홍길동",
                    "01012345678",
                    List.of(
                            new OrderItemCreateCommand(productId1, 1)
                    )
            );

            when(productPort.deductStock(anyList()))
                    .thenReturn(List.of(productInfo(productId1, sellerId1, ProductOrderStatus.NOT_FOR_SALE, BigDecimal.valueOf(1000))));

            assertThatThrownBy(() -> orderCreateService.createByDeposit(memberId, command))
                    .isInstanceOf(CustomException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.PRODUCT_NOT_ORDERABLE);

            verify(orderRepository, never()).save(any(Order.class));
            verifyNoInteractions(paymentPort, deliveryRepository);
        }

        @Test
        @DisplayName("결제가 실패하면 PAYMENT_FAILED 예외가 나고 결제 실패를 알린다")
        void 결제가_실패하면_PAYMENT_FAILED_예외가_나고_결제_실패가_알려지며_배송은_만들어지지_않는다() {
            OrderCreateCommand command = validCommand();

            when(productPort.deductStock(anyList()))
                    .thenReturn(validProducts());

            when(orderRepository.save(any(Order.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            when(paymentPort.requestPayment(any(PaymentRequest.class)))
                    .thenAnswer(invocation -> paymentResult(invocation.getArgument(0), PaymentStatus.FAILED));

            assertThatThrownBy(() -> orderCreateService.createByDeposit(memberId, command))
                    .isInstanceOf(CustomException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.PAYMENT_FAILED);

            verify(orderEventPort).announcePaymentFailed(any(Order.class));
            verify(orderEventPort, never()).announceOrderConfirmed(any(Order.class), any(Instant.class));
            verifyNoInteractions(deliveryRepository);
        }

        @Test
        @DisplayName("정상 주문이면 확정된 주문을 돌려주고 배송 생성과 주문 확정 알림이 일어난다")
        void 결제가_성공하면_확정된_주문을_반환하고_배송을_만들고_주문_확정을_알린다() {
            OrderCreateCommand command = validCommand();

            when(productPort.deductStock(anyList()))
                    .thenReturn(validProducts());

            when(orderRepository.save(any(Order.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            when(paymentPort.requestPayment(any(PaymentRequest.class)))
                    .thenAnswer(invocation -> paymentResult(invocation.getArgument(0), PaymentStatus.SUCCESS));

            Order order = orderCreateService.createByDeposit(memberId, command);

            assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
            assertThat(order.getBuyerId()).isEqualTo(memberId);
            assertThat(order.getItems()).hasSize(2);

            verify(deliveryRepository).saveAll(deliveriesCaptor.capture());
            assertThat(deliveriesCaptor.getValue())
                    .extracting(Delivery::getOrderItem)
                    .containsExactlyElementsOf(order.getItems());
            ArgumentCaptor<PaymentRequest> requestCaptor = ArgumentCaptor.forClass(PaymentRequest.class);
            verify(paymentPort).requestPayment(requestCaptor.capture());
            verify(orderEventPort).announceOrderConfirmed(order, requestCaptor.getValue().requestedAt());
            verify(orderEventPort, never()).announcePaymentFailed(any(Order.class));
        }

        @Test
        @DisplayName("상품 조회 요청이 주문 요청 수량과 상품 ID 기준으로 만들어진다")
        void 재고_차감_요청은_주문_항목의_상품_ID와_수량을_순서대로_담는다() {
            OrderCreateCommand command = validCommand();

            when(productPort.deductStock(anyList()))
                    .thenReturn(validProducts());

            when(orderRepository.save(any(Order.class)))
                    .thenAnswer(invocation -> invocation.getArgument(0));

            when(paymentPort.requestPayment(any(PaymentRequest.class)))
                    .thenAnswer(invocation -> paymentResult(invocation.getArgument(0), PaymentStatus.SUCCESS));

            orderCreateService.createByDeposit(memberId, command);

            @SuppressWarnings("unchecked")
            ArgumentCaptor<List<ProductStockDeductRequest>> captor = ArgumentCaptor.forClass((Class) List.class);
            verify(productPort).deductStock(captor.capture());

            List<ProductStockDeductRequest> actual = captor.getValue();
            assertThat(actual).hasSize(2);
            assertThat(actual)
                    .extracting(ProductStockDeductRequest::productId)
                    .containsExactly(productId1, productId2);
            assertThat(actual)
                    .extracting(ProductStockDeductRequest::quantity)
                    .containsExactly(1, 2);
        }

        private OrderCreateCommand validCommand() {
            return new OrderCreateCommand(
                    "서울시 강남구",
                    "101동 101호",
                    "12345",
                    "홍길동",
                    "01012345678",
                    List.of(
                            new OrderItemCreateCommand(productId1, 1),
                            new OrderItemCreateCommand(productId2, 2)
                    )
            );
        }

        private List<ProductInfo> validProducts() {
            return List.of(
                    productInfo(productId1, sellerId1, ProductOrderStatus.ORDERABLE, BigDecimal.valueOf(1000)),
                    productInfo(productId2, sellerId2, ProductOrderStatus.ORDERABLE, BigDecimal.valueOf(1500))
            );
        }

        private PaymentResult paymentResult(PaymentRequest request, PaymentStatus status) {
            return new PaymentResult(request.orderId(), request.totalPrice(), status, null);
        }

        private ProductInfo productInfo(
                UUID productId,
                UUID sellerId,
                ProductOrderStatus status,
                BigDecimal price
        ) {
            return new ProductInfo(
                    productId,
                    sellerId,
                    "상품-" + productId,
                    price,
                    "thumbnail-key",
                    status
            );
        }
    }
}
