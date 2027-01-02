package com.goods.order.application.service;

import com.goods.order.application.dto.AuctionWinAcceptCommand;
import com.goods.order.application.port.OrderEventPort;
import com.goods.order.application.port.PaymentPort;
import com.goods.order.application.port.dto.request.PaymentRequest;
import com.goods.order.application.port.dto.response.PaymentResult;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.repository.DeliveryRepository;
import com.goods.order.domain.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuctionWinAcceptService {

    private final OrderRepository orderRepository;
    private final OrderEventPort orderEventPort;
    private final PaymentPort paymentPort;
    private final DeliveryRepository deliveryRepository;

    @Transactional
    public Order acceptWinByDeposit(UUID memberId, AuctionWinAcceptCommand command) {
        Instant paidAt = Instant.now();
        Order order = acceptWin(memberId, command, paidAt);

        try {
            requestPayment(order, paidAt);
        } catch (CustomException e) {
            log.warn("경매 결제 실패. orderId={}", order.getOrderId());
            throw e;
        }

        order.confirm();
        deliveryRepository.saveAll(order.prepareDeliveries());
        orderEventPort.announceOrderConfirmed(order, paidAt);
        return order;
    }

    @Transactional
    public Order acceptWinByPg(UUID memberId, AuctionWinAcceptCommand command) {
        return acceptWin(memberId, command, Instant.now());
    }

    private Order acceptWin(UUID memberId,
                            AuctionWinAcceptCommand command,
                            Instant acceptedAt)
    {
        Order order = orderRepository.findByOrderIdAndBuyerIdForUpdate(command.orderId(), memberId)
                .orElseThrow(() -> new CustomException(ErrorCode.ORDER_NOT_FOUND));
        order.acceptWin(command.address(),
                        command.addressDetail(),
                        command.zipCode(),
                        command.receiver(),
                        command.receiverPhone(),
                        LocalDateTime.ofInstant(acceptedAt, ZoneId.systemDefault()));
        return order;
    }

    private void requestPayment(Order order, Instant requestedAt) {
        PaymentResult paymentResult = paymentPort.requestPayment(PaymentRequest.create(order, requestedAt));
        paymentResult.validatePaid(order);
    }
}
