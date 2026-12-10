package com.goods.order.application.service;

import com.goods.order.application.dto.ReturnInspectCommand;
import com.goods.order.application.dto.ReturnInspectResult;
import com.goods.order.application.port.OrderEventPort;
import com.goods.order.application.port.dto.response.PaymentRefundResult;
import com.goods.order.application.processor.PaymentProcessor;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Claim;
import com.goods.order.domain.entity.Delivery;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.entity.OrderItem;
import com.goods.order.domain.entity.ReturnRequest;
import com.goods.order.domain.enumtype.InspectionResult;
import com.goods.order.domain.enumtype.OrderItemStatus;
import com.goods.order.domain.enumtype.PaymentStatus;
import com.goods.order.domain.enumtype.ReturnRequestStatus;
import com.goods.order.domain.repository.DeliveryRepository;
import com.goods.order.domain.repository.ReturnRequestRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReturnInspectService {

    private final ReturnRequestRepository returnRequestRepository;
    private final DeliveryRepository deliveryRepository;
    private final PaymentProcessor paymentProcessor;
    private final OrderEventPort orderEventPort;

    @Transactional
    public ReturnInspectResult inspect(UUID returnRequestId, UUID sellerMemberId, ReturnInspectCommand command) {
        validateRequest(command);

        ReturnRequest returnRequest = returnRequestRepository.findById(returnRequestId)
                .orElseThrow(() -> new CustomException(ErrorCode.RETURN_REQUEST_NOT_FOUND));

        validateSellerAuthority(returnRequest, sellerMemberId);
        validateInspectable(returnRequest);

        if (command.inspectionResult() == InspectionResult.PASS) {
            return processPass(returnRequest, command);
        }
        return processFail(returnRequest, command);
    }

    private void validateRequest(ReturnInspectCommand command) {
        if (command.inspectionResult() == InspectionResult.PASS && command.responsibilityType() == null) {
            throw new CustomException(ErrorCode.INVALID_INSPECTION_REQUEST);
        }
        if (command.inspectionResult() == InspectionResult.FAIL
                && (command.rejectReason() == null || command.rejectReason().isBlank())) {
            throw new CustomException(ErrorCode.INVALID_INSPECTION_REQUEST);
        }
    }

    private void validateSellerAuthority(ReturnRequest returnRequest, UUID sellerMemberId) {
        if (!returnRequest.getSellerId().equals(sellerMemberId)) {
            throw new CustomException(ErrorCode.ORDER_FORBIDDEN);
        }
    }

    private void validateInspectable(ReturnRequest returnRequest) {
        if (returnRequest.getStatus() != ReturnRequestStatus.RECEIVED) {
            throw new CustomException(ErrorCode.RETURN_NOT_INSPECTABLE);
        }
    }

    private ReturnInspectResult processPass(ReturnRequest returnRequest, ReturnInspectCommand command) {
        Claim claim = returnRequest.getClaim();
        OrderItem orderItem = returnRequest.getOrderItem();
        Order order = orderItem.getOrder();

        claim.assignResponsibility(command.responsibilityType());

        PaymentRefundResult refundResult = paymentProcessor.sellerRefund(
                order,
                List.of(orderItem),
                claim.getClaimId(),
                claim.getReason()
        );
        if (refundResult.status() != PaymentStatus.SUCCESS) {
            throw new CustomException(ErrorCode.REFUND_FAILED);
        }

        orderItem.completeReturn();
        deliveryRepository.findByOrderItemId(orderItem.getOrderItemId()).ifPresent(Delivery::cancel);
        updateOrderStatus(order);

        returnRequest.completeInspection(InspectionResult.PASS);
        returnRequest.complete();
        claim.complete();

        orderEventPort.announceReturnCompleted(order, returnRequest, orderItem, refundResult.refundedAmount());
        orderEventPort.announceOrderCanceled(order, List.of(orderItem), refundResult.canceledAt());

        return new ReturnInspectResult(
                returnRequest.getReturnRequestId(),
                returnRequest.getStatus(),
                InspectionResult.PASS,
                refundResult.refundedAmount(),
                LocalDateTime.ofInstant(refundResult.canceledAt(), ZoneId.systemDefault())
        );
    }

    private ReturnInspectResult processFail(ReturnRequest returnRequest, ReturnInspectCommand command) {
        Claim claim = returnRequest.getClaim();
        OrderItem orderItem = returnRequest.getOrderItem();

        if (command.responsibilityType() != null) {
            claim.assignResponsibility(command.responsibilityType());
        }

        returnRequest.completeInspection(InspectionResult.FAIL);
        returnRequest.fail(command.rejectReason());
        claim.reject(command.rejectReason());

        if (orderItem.getStatus() == OrderItemStatus.RETURN_REQUESTED) {
            orderItem.cancelReturn();
        }

        return new ReturnInspectResult(
                returnRequest.getReturnRequestId(),
                returnRequest.getStatus(),
                InspectionResult.FAIL,
                BigDecimal.ZERO,
                LocalDateTime.now()
        );
    }

    private void updateOrderStatus(Order order) {
        boolean hasRemaining = order.getItems().stream()
                .anyMatch(i -> !isCanceled(i));
        order.cancel(hasRemaining);
    }

    private boolean isCanceled(OrderItem item) {
        return item.getStatus() == OrderItemStatus.CANCELED;
    }
}
