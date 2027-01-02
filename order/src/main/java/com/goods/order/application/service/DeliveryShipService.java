package com.goods.order.application.service;

import com.goods.order.application.dto.DeliveryShipResult;
import com.goods.order.application.port.DeliveryCompletionPort;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.CourierCompany;
import com.goods.order.domain.entity.Delivery;
import com.goods.order.domain.repository.CourierRepository;
import com.goods.order.domain.repository.DeliveryRepository;
import com.goods.order.domain.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class DeliveryShipService {

    private final DeliveryRepository deliveryRepository;
    private final OrderRepository orderRepository;
    private final CourierRepository courierRepository;
    private final DeliveryCompletionPort deliveryCompletionPort;

    @Transactional
    public DeliveryShipResult startShip(UUID deliveryId, UUID sellerId, String courierName, String invoiceNumber) {
        lockOrderOf(deliveryId);

        Delivery delivery = deliveryRepository.findByDeliveryId(deliveryId)
                .orElseThrow(() -> new CustomException(ErrorCode.DELIVERY_NOT_FOUND));

        CourierCompany courier = courierRepository.findByNameAndActiveTrue(courierName)
                .orElseThrow(() -> new CustomException(ErrorCode.COURIER_NOT_FOUND));

        delivery.ship(sellerId, courier, invoiceNumber);

        log.info("배송 시작 - deliveryId: {}, courier: {}, invoiceNumber: {}", deliveryId, courier.getName(), invoiceNumber);

        deliveryCompletionPort.scheduleDeliveryComplete(deliveryId);

        return DeliveryShipResult.from(delivery, courier.getName());
    }

    private void lockOrderOf(UUID deliveryId) {
        UUID orderId = deliveryRepository.findOrderIdByDeliveryId(deliveryId)
                .orElseThrow(() -> new CustomException(ErrorCode.DELIVERY_NOT_FOUND));
        orderRepository.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new CustomException(ErrorCode.ORDER_NOT_FOUND));
    }
}
