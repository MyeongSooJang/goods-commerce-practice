package com.goods.order.application.service;

import com.goods.order.application.dto.DeliveryShipResult;
import com.goods.order.application.port.DeliveryCompletionPort;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.CourierCompany;
import com.goods.order.domain.entity.Delivery;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.repository.CourierRepository;
import com.goods.order.domain.repository.DeliveryRepository;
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
    private final CourierRepository courierRepository;
    private final DeliveryCompletionPort deliveryCompletionPort;

    @Transactional
    public DeliveryShipResult startShip(UUID deliveryId, UUID sellerId, String courierName, String invoiceNumber) {
        Delivery delivery = deliveryRepository.findByDeliveryId(deliveryId)
                .orElseThrow(() -> new CustomException(ErrorCode.DELIVERY_NOT_FOUND));

        if (!delivery.getSellerId().equals(sellerId)) {
            throw new CustomException(ErrorCode.ORDER_FORBIDDEN);
        }

        CourierCompany courier = courierRepository.findByNameAndActiveTrue(courierName)
                .orElseThrow(() -> new CustomException(ErrorCode.COURIER_NOT_FOUND));

        delivery.ship(courier.getCode(), invoiceNumber);
        delivery.getOrderItem().startShip();

        Order order = delivery.getOrderItem().getOrder();
        order.markShipping();

        log.info("배송 시작 - deliveryId: {}, courier: {}, invoiceNumber: {}", deliveryId, courier.getName(), invoiceNumber);

        deliveryCompletionPort.scheduleDeliveryComplete(deliveryId);

        return DeliveryShipResult.from(delivery, courier.getName());
    }
}
