package com.goods.order.application.service;

import com.goods.order.application.port.OrderEventPort;
import com.goods.order.application.port.dto.response.PaymentRefundResult;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Claim;
import com.goods.order.domain.entity.Delivery;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.entity.OrderItem;
import com.goods.order.domain.entity.ReturnRequest;
import com.goods.order.domain.repository.ClaimRepository;
import com.goods.order.domain.repository.DeliveryRepository;
import com.goods.order.domain.repository.OrderRepository;
import com.goods.order.domain.repository.ReturnRequestRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderRefundResultService {

    private final OrderRepository orderRepository;
    private final ClaimRepository claimRepository;
    private final ReturnRequestRepository returnRequestRepository;
    private final DeliveryRepository deliveryRepository;
    private final OrderEventPort orderEventPort;

    @Transactional
    public void applyRefundResult(UUID refundRequestId, PaymentRefundResult refundResult) {
        if (refundResult.isProcessing()) {
            return;
        }

        Order order = orderRepository.findByOrderIdForUpdate(refundResult.orderId())
                .orElseThrow(() -> new CustomException(ErrorCode.ORDER_NOT_FOUND));
        List<Claim> claims = claimRepository.findAllRefundProcessing(refundRequestId);
        if (claims.isEmpty()) {
            log.info("이미 반영한 환불 결과입니다. refundRequestId={}", refundRequestId);
            return;
        }

        List<ReturnRequest> returnRequests = returnRequestRepository.findAllByClaims(claims);
        if (refundResult.isSucceeded()) {
            completeRefund(order, claims, returnRequests, refundResult);
            return;
        }
        failRefund(claims, returnRequests);
        log.warn("환불에 실패해 취소·반품을 되돌렸습니다. orderId={}, refundRequestId={}", order.getOrderId(), refundRequestId);
    }

    private void completeRefund(
            Order order,
            List<Claim> claims,
            List<ReturnRequest> returnRequests,
            PaymentRefundResult refundResult
    ) {
        LocalDateTime now = LocalDateTime.now();
        claims.forEach(claim -> claim.completeRefund(now));
        returnRequests.forEach(returnRequest -> returnRequest.completeRefund(now));
        order.updateStatusAfterCancel(now);

        List<OrderItem> canceledItems = claims.stream().map(Claim::getOrderItem).toList();
        canceledItems.forEach(this::cancelDelivery);

        returnRequests.forEach(returnRequest -> orderEventPort.announceReturnCompleted(
                order,
                returnRequest,
                returnRequest.getOrderItem(),
                refundResult.totalRefundAmount()
        ));
        orderEventPort.announceOrderCanceled(order, canceledItems, refundResult.processedAt());
    }

    private void failRefund(List<Claim> claims, List<ReturnRequest> returnRequests) {
        LocalDateTime now = LocalDateTime.now();
        claims.forEach(claim -> claim.failRefund(now));
        returnRequests.forEach(returnRequest -> returnRequest.failRefund(now));
    }

    private void cancelDelivery(OrderItem orderItem) {
        deliveryRepository.findByOrderItemId(orderItem.getOrderItemId()).ifPresent(Delivery::cancel);
    }
}
