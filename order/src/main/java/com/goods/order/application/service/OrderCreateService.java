package com.goods.order.application.service;

import com.goods.order.application.dto.OrderCreateCommand;
import com.goods.order.application.port.OrderEventPort;
import com.goods.order.application.port.PaymentPort;
import com.goods.order.application.port.ProductPort;
import com.goods.order.application.port.dto.request.PaymentRequest;
import com.goods.order.application.port.dto.response.PaymentResult;
import com.goods.order.application.port.dto.response.ProductInfo;
import com.goods.order.common.exception.CustomException;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.repository.DeliveryRepository;
import com.goods.order.domain.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderCreateService {

    private final OrderRepository orderRepository;
    private final ProductPort productPort;
    private final PaymentPort paymentPort;
    private final DeliveryRepository deliveryRepository;
    private final OrderEventPort orderEventPort;
    private final OrderNumberGenerator orderNumberGenerator;

    @Transactional
    public Order createByDeposit(UUID memberId, OrderCreateCommand command) {
        Order order = createOrder(memberId, command);
        Instant paidAt = Instant.now();

        try {
            requestPayment(order, paidAt);
        } catch (CustomException e) {
            log.warn("결제 실패. orderId={}", order.getOrderId());
            orderEventPort.announcePaymentFailed(order);
            throw e;
        }

        order.confirm();
        deliveryRepository.saveAll(order.prepareDeliveries());
        orderEventPort.announceOrderConfirmed(order, paidAt);

        return order;
    }

    @Transactional
    public Order createByPg(UUID memberId, OrderCreateCommand command) {
        return createOrder(memberId, command);
    }

    private Order createOrder(UUID memberId, OrderCreateCommand command) {
        List<ProductInfo> products = productPort.deductStock(command.createStockDeductRequests());
        Order order = Order.create(
                orderNumberGenerator.generateUnique(),
                memberId,
                command.address(),
                command.addressDetail(),
                command.zipCode(),
                command.receiver(),
                command.receiverPhone(),
                command.createOrderProducts(products)
        );
        return orderRepository.save(order);
    }

    private void requestPayment(Order order, Instant requestedAt) {
        PaymentResult paymentResult = paymentPort.requestPayment(PaymentRequest.create(order, requestedAt));
        paymentResult.validatePaid(order);
    }
}
