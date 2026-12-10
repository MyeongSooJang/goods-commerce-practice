package com.goods.order.application.service;

import com.goods.order.application.dto.AuctionWinAcceptCommand;
import com.goods.order.application.port.OrderEventPort;
import com.goods.order.application.processor.PaymentProcessor;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuctionWinAcceptService {

    private final OrderRepository orderRepository;
    private final OrderEventPort orderEventPort;
    private final PaymentProcessor paymentProcessor;
    private final DeliveryCreateService deliveryCreateService;

    @Transactional
    public Order acceptWinByDeposit(UUID memberId, AuctionWinAcceptCommand command) {
        Order order = findAndValidate(memberId, command.orderId());

        order.assignShippingInfo(
                command.address(),
                command.addressDetail(),
                command.zipCode(),
                command.receiver(),
                command.receiverPhone()
        );

        try {
            paymentProcessor.process(order);
        } catch (CustomException e) {
            log.warn("경매 결제 실패. orderId={}", order.getOrderId());
            orderEventPort.announcePaymentFailed(order);
            throw e;
        }

        order.confirm();
        deliveryCreateService.create(order);
        orderEventPort.announceOrderConfirmed(order);
        return order;
    }

    @Transactional
    public Order acceptWinByPg(UUID memberId, AuctionWinAcceptCommand command) {
        Order order = findAndValidate(memberId, command.orderId());

        order.assignShippingInfo(
                command.address(),
                command.addressDetail(),
                command.zipCode(),
                command.receiver(),
                command.receiverPhone()
        );
        return order;
    }

    private Order findAndValidate(UUID memberId, UUID orderId) {
        Order order = orderRepository.findByOrderIdAndBuyerId(orderId, memberId)
                .orElseThrow(() -> new CustomException(ErrorCode.ORDER_NOT_FOUND));

        if (order.isShippingInfoAssigned()) {
            throw new CustomException(ErrorCode.ORDER_ALREADY_ACCEPTED);
        }

        return order;
    }
}
