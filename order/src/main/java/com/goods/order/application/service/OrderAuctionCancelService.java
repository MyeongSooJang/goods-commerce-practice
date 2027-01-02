package com.goods.order.application.service;

import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Delivery;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.entity.OrderItem;
import com.goods.order.domain.model.Claims;
import com.goods.order.domain.repository.ClaimRepository;
import com.goods.order.domain.repository.DeliveryRepository;
import com.goods.order.domain.repository.OrderRepository;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderAuctionCancelService {

    private final OrderRepository orderRepository;
    private final ClaimRepository claimRepository;
    private final DeliveryRepository deliveryRepository;
    private final OrderRefundService orderRefundService;
    private final TransactionTemplate transactionTemplate;

    @Transactional
    public void cancelUnpaidOrders(UUID auctionId, LocalDateTime now) {
        orderRepository.findAllByAuctionIdForUpdate(auctionId)
                .forEach(order -> cancelLostOrder(order, now));
    }

    public void cancelPaidOrder(UUID orderId, LocalDateTime now) {
        UUID refundRequestId = UUID.randomUUID();
        Claims refundClaims = transactionTemplate.execute(
                status -> cancelLostPaidOrder(orderId, refundRequestId, now)
        );
        if (!refundClaims.isEmpty()) {
            orderRefundService.requestRefund(refundRequestId);
        }
    }

    private void cancelLostOrder(Order order, LocalDateTime now) {
        boolean canceled = order.cancelByLostWin(now);
        log.info("낙찰을 잃은 주문 처리. orderId={}, canceled={}, status={}", order.getOrderId(), canceled, order.getStatus());
    }

    private Claims cancelLostPaidOrder(UUID orderId,
                                       UUID refundRequestId,
                                       LocalDateTime now)
    {
        Order order = orderRepository.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new CustomException(ErrorCode.ORDER_NOT_FOUND));
        if (order.isShippingStarted()) {
            log.error("[관리자 확인 필요] 낙찰을 잃은 주문의 배송이 이미 출발해 자동으로 취소하지 않습니다. orderId={}, auctionId={}, status={}",
                      orderId, order.getAuctionId(), order.getStatus());
        }

        Claims previousClaims = new Claims(claimRepository.findAllByOrderId(orderId));
        Claims refundClaims = order.cancelPaidByLostWin(previousClaims, refundRequestId, now);
        claimRepository.saveAll(refundClaims.claims());
        refundClaims.findOrderItems().forEach(this::cancelDelivery);
        log.info("낙찰을 잃은 결제 완료 주문 처리. orderId={}, status={}, refundItemCount={}",
                 orderId, order.getStatus(), refundClaims.claims().size());
        return refundClaims;
    }

    private void cancelDelivery(OrderItem orderItem) {
        deliveryRepository.findByOrderItemId(orderItem.getOrderItemId()).ifPresent(Delivery::cancel);
    }
}
