package com.goods.order.application.service;

import com.goods.order.application.dto.OrderCancelCommand;
import com.goods.order.application.dto.OrderCancelResult;
import com.goods.order.application.dto.ReturnInspectCommand;
import com.goods.order.application.dto.ReturnInspectResult;
import com.goods.order.application.port.OrderEventPort;
import com.goods.order.application.port.PaymentPort;
import com.goods.order.application.port.dto.request.PaymentRefundRequest;
import com.goods.order.application.port.dto.request.SellerRefundRequest;
import com.goods.order.application.port.dto.response.PaymentRefundResult;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Claim;
import com.goods.order.domain.entity.Delivery;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.entity.OrderItem;
import com.goods.order.domain.entity.ReturnRequest;
import com.goods.order.domain.enumtype.PickupType;
import com.goods.order.domain.enumtype.PurchaseConfirmationType;
import com.goods.order.domain.enumtype.RefundStatus;
import com.goods.order.domain.model.Claims;
import com.goods.order.domain.model.FailedPaymentRefund;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import com.goods.order.domain.repository.ClaimRepository;
import com.goods.order.domain.repository.DeliveryRepository;
import com.goods.order.domain.repository.OrderRepository;
import com.goods.order.domain.repository.ReturnRequestRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderRefundService {

    private static final String MOCK_CARRIER = "MOCK_CARRIER";
    private static final String MOCK_RETURN_ADDRESS = "TBD";

    private final OrderRepository orderRepository;
    private final ClaimRepository claimRepository;
    private final ReturnRequestRepository returnRequestRepository;
    private final DeliveryRepository deliveryRepository;
    private final PaymentPort paymentPort;
    private final OrderEventPort orderEventPort;
    private final TransactionTemplate transactionTemplate;

    public OrderCancelResult cancelOrder(UUID orderId, UUID memberId, OrderCancelCommand command) {
        UUID refundRequestId = UUID.randomUUID();
        Claims claims = transactionTemplate.execute(
                status -> startCancel(orderId, memberId, command, refundRequestId)
        );
        if (!claims.hasCancel()) {
            return OrderCancelResult.create(orderId, claims.countReturns());
        }

        PaymentRefundResult refundResult = requestRefund(refundRequestId);
        if (!claims.hasReturn()) {
            refundResult.validateNotFailed();
        }
        return OrderCancelResult.create(refundResult, claims.countCancels(), claims.countReturns());
    }

    public ReturnInspectResult inspectReturn(UUID returnRequestId, UUID sellerId, ReturnInspectCommand command) {
        if (command.isPass()) {
            return passInspection(returnRequestId, sellerId, command);
        }
        return transactionTemplate.execute(status -> rejectReturn(returnRequestId, sellerId, command));
    }

    public Page<FailedPaymentRefund> findFailedPaymentRefunds(Pageable pageable) {
        return claimRepository.findFailedPaymentRefunds(pageable);
    }

    public RefundStatus retryPaymentRefund(UUID orderId, UUID adminId) {
        UUID refundRequestId = UUID.randomUUID();
        transactionTemplate.executeWithoutResult(status -> restartPaymentRefund(orderId, refundRequestId));
        log.info("거절된 결제 환불을 다시 요청합니다. adminId={}, orderId={}, refundRequestId={}",
                 adminId, orderId, refundRequestId);
        return requestRefund(refundRequestId).status();
    }

    public PaymentRefundResult requestRefund(UUID refundRequestId) {
        Claims claims = new Claims(claimRepository.findAllByRefundRequestId(refundRequestId));
        PaymentRefundResult refundResult = claims.hasReturn()
                ? paymentPort.requestSellerRefund(SellerRefundRequest.create(refundRequestId, claims))
                : paymentPort.requestRefund(PaymentRefundRequest.create(refundRequestId, claims));
        applyRefundResult(refundRequestId, refundResult);
        return refundResult;
    }

    public void applyRefundResult(UUID refundRequestId, PaymentRefundResult refundResult) {
        if (refundResult.isProcessing()) {
            return;
        }
        transactionTemplate.executeWithoutResult(status -> finishRefund(refundRequestId, refundResult));
    }

    private Claims startCancel(UUID orderId, UUID memberId, OrderCancelCommand command, UUID refundRequestId) {
        Order order = findOrderForUpdate(orderId);
        List<Claim> requestedClaims = command.items().stream()
                .map(item -> order.requestClaim(
                        memberId,
                        item.orderItemId(),
                        item.reason(),
                        item.detailReason(),
                        command.requesterType()
                ))
                .toList();
        Claims claims = new Claims(requestedClaims);
        claims.validateAuctionDepositForfeit(command.auctionDepositForfeitAcknowledged());
        claims.findReturnItems().forEach(this::validateReturnNotDuplicated);
        claims.startCancelRefund(refundRequestId, LocalDateTime.now());

        claimRepository.saveAll(requestedClaims);
        saveReturnRequests(claims);
        if (claims.hasReturn()) {
            orderEventPort.announceReturnRequested(order, claims.findReturnItems());
        }
        return claims;
    }

    private void restartPaymentRefund(UUID orderId, UUID refundRequestId) {
        findOrderForUpdate(orderId);
        Claims claims = new Claims(claimRepository.findAllByOrderId(orderId));
        claims.restartPaymentRefund(refundRequestId, LocalDateTime.now());
    }

    private void validateReturnNotDuplicated(OrderItem orderItem) {
        if (returnRequestRepository.existsActiveByOrderItemId(orderItem.getOrderItemId())) {
            throw new CustomException(ErrorCode.RETURN_ALREADY_REQUESTED);
        }
    }

    private void saveReturnRequests(Claims claims) {
        List<ReturnRequest> returnRequests = claims.createReturnRequests(PickupType.PICKUP_REQUEST, MOCK_RETURN_ADDRESS);
        returnRequests.forEach(this::startMockPickup);
        returnRequestRepository.saveAll(returnRequests);
    }

    // TODO: 실제 운영에선 carrier API 연동으로 송장 발급 + 상태 전이
    private void startMockPickup(ReturnRequest returnRequest) {
        returnRequest.registerTracking(MOCK_CARRIER, generateMockTrackingNumber());
        returnRequest.requestPickup();
        returnRequest.confirmPickup();
    }

    private String generateMockTrackingNumber() {
        return "MOCK-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase();
    }

    private ReturnInspectResult passInspection(UUID returnRequestId, UUID sellerId, ReturnInspectCommand command) {
        UUID refundRequestId = UUID.randomUUID();
        transactionTemplate.executeWithoutResult(status -> findReturnRequestForUpdate(returnRequestId)
                .startRefund(sellerId, command.responsibilityType(), refundRequestId, LocalDateTime.now()));

        PaymentRefundResult refundResult = requestRefund(refundRequestId);
        refundResult.validateNotFailed();
        return ReturnInspectResult.create(returnRequestId, refundResult);
    }

    private ReturnInspectResult rejectReturn(UUID returnRequestId, UUID sellerId, ReturnInspectCommand command) {
        LocalDateTime now = LocalDateTime.now();
        ReturnRequest returnRequest = findReturnRequestForUpdate(returnRequestId);
        returnRequest.reject(sellerId, command.responsibilityType(), command.rejectReason(), now);
        return ReturnInspectResult.create(returnRequest, now);
    }

    private void finishRefund(UUID refundRequestId, PaymentRefundResult refundResult) {
        Order order = findOrderForUpdate(refundResult.orderId());
        Claims claims = new Claims(claimRepository.findAllRefundProcessing(refundRequestId));
        if (claims.isEmpty()) {
            log.info("이미 반영한 환불 결과입니다. refundRequestId={}", refundRequestId);
            return;
        }

        if (claims.hasPaymentRefund()) {
            finishPaymentRefund(order, claims, refundResult);
            return;
        }

        List<ReturnRequest> returnRequests = returnRequestRepository.findAllByClaims(claims.claims());
        if (refundResult.isSucceeded()) {
            completeRefund(order, claims, returnRequests, refundResult);
            return;
        }
        failRefund(claims, returnRequests);
        log.warn("환불에 실패해 취소·반품을 되돌렸습니다. orderId={}, refundRequestId={}", order.getOrderId(), refundRequestId);
    }

    private void finishPaymentRefund(Order order,
                                     Claims claims,
                                     PaymentRefundResult refundResult)
    {
        LocalDateTime now = LocalDateTime.now();
        if (refundResult.isSucceeded()) {
            claims.completeRefund(now);
            log.info("취소된 주문의 결제 금액을 환불했습니다. orderId={}", order.getOrderId());
            return;
        }
        claims.failRefund(now);
        log.error("취소된 주문의 결제 금액을 환불하지 못했습니다. 확인이 필요합니다. orderId={}", order.getOrderId());
    }

    private void completeRefund(
            Order order,
            Claims claims,
            List<ReturnRequest> returnRequests,
            PaymentRefundResult refundResult
    ) {
        LocalDateTime now = LocalDateTime.now();
        claims.completeRefund(now);
        returnRequests.forEach(returnRequest -> returnRequest.completeRefund(now));
        order.updateStatusAfterCancel(now);

        List<OrderItem> canceledItems = claims.findOrderItems();
        canceledItems.forEach(this::cancelDelivery);

        returnRequests.forEach(returnRequest -> orderEventPort.announceReturnCompleted(
                order,
                returnRequest,
                returnRequest.getOrderItem(),
                refundResult.totalRefundAmount()
        ));
        orderEventPort.announceOrderCanceled(order, canceledItems, refundResult.processedAt());
        order.findSettledSellerIds(canceledItems).forEach(sellerId ->
                orderEventPort.announcePurchaseConfirmed(order, sellerId, PurchaseConfirmationType.MANUAL));
    }

    private void failRefund(Claims claims, List<ReturnRequest> returnRequests) {
        LocalDateTime now = LocalDateTime.now();
        claims.failRefund(now);
        returnRequests.forEach(returnRequest -> returnRequest.failRefund(now));
    }

    private void cancelDelivery(OrderItem orderItem) {
        deliveryRepository.findByOrderItemId(orderItem.getOrderItemId()).ifPresent(Delivery::cancel);
    }

    private Order findOrderForUpdate(UUID orderId) {
        return orderRepository.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new CustomException(ErrorCode.ORDER_NOT_FOUND));
    }

    private ReturnRequest findReturnRequestForUpdate(UUID returnRequestId) {
        return returnRequestRepository.findByIdForUpdate(returnRequestId)
                .orElseThrow(() -> new CustomException(ErrorCode.RETURN_REQUEST_NOT_FOUND));
    }
}
