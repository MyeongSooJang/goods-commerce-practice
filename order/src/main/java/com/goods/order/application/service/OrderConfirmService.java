package com.goods.order.application.service;

import com.goods.order.application.port.OrderEventPort;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.PurchaseConfirmationType;
import com.goods.order.domain.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderConfirmService {

    private final OrderRepository orderRepository;
    private final OrderEventPort orderEventPort;

    @Transactional
    public void confirm(UUID orderId, UUID memberId) {
        Order order = findOrderForUpdate(orderId, memberId);
        List<UUID> settledSellerIds = order.complete();
        announcePurchaseConfirmed(order, settledSellerIds, PurchaseConfirmationType.MANUAL);
        log.info("구매 확정 완료. orderId={}", orderId);
    }

    @Transactional
    public void confirmItem(UUID orderId, UUID orderItemId, UUID memberId) {
        Order order = findOrderForUpdate(orderId, memberId);
        List<UUID> settledSellerIds = order.completeItem(orderItemId);
        announcePurchaseConfirmed(order, settledSellerIds, PurchaseConfirmationType.MANUAL);
        log.info("단품 구매 확정 완료. orderId={}, orderItemId={}", orderId, orderItemId);
    }

    @Transactional
    public void confirmAutomatically(UUID orderId) {
        Order order = orderRepository.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new CustomException(ErrorCode.ORDER_NOT_FOUND));
        List<UUID> settledSellerIds = order.complete();
        announcePurchaseConfirmed(order, settledSellerIds, PurchaseConfirmationType.AUTO);
    }

    private Order findOrderForUpdate(UUID orderId, UUID memberId) {
        return orderRepository.findByOrderIdAndBuyerIdForUpdate(orderId, memberId)
                .orElseThrow(() -> new CustomException(ErrorCode.ORDER_NOT_FOUND));
    }

    private void announcePurchaseConfirmed(
            Order order,
            List<UUID> sellerIds,
            PurchaseConfirmationType confirmationType
    ) {
        sellerIds.forEach(sellerId -> orderEventPort.announcePurchaseConfirmed(order, sellerId, confirmationType));
    }
}
