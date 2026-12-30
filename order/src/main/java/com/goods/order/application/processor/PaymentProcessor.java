package com.goods.order.application.processor;

import com.goods.order.application.port.PaymentPort;
import com.goods.order.application.port.dto.request.PaymentRefundLineRequest;
import com.goods.order.application.port.dto.request.PaymentRefundRequest;
import com.goods.order.application.port.dto.request.PaymentRequest;
import com.goods.order.application.port.dto.request.PaymentRequestOrderLine;
import com.goods.order.application.port.dto.request.SellerRefundRequest;
import com.goods.order.application.port.dto.response.PaymentRefundResult;
import com.goods.order.application.port.dto.response.PaymentResult;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Claim;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.enumtype.PaymentRefundType;
import com.goods.order.domain.enumtype.PaymentStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentProcessor {

    private final PaymentPort paymentPort;

    public void process(Order order) {
        PaymentRequest request = toPaymentRequest(order);
        PaymentResult result = paymentPort.requestPayment(request);
        validate(order, result);
    }

    private PaymentRequest toPaymentRequest(Order order) {
        return new PaymentRequest(
                order.getOrderId(),
                order.getBuyerId(),
                order.getTotalPrice(),
                Instant.now(),
                order.getItems().stream()
                        .map(item -> new PaymentRequestOrderLine(
                                item.getOrderItemId(),
                                item.getSellerId(),
                                item.getUnitPriceSnapshot(),
                                item.getQuantity(),
                                item.getTotalPrice(item.getUnitPriceSnapshot(), item.getQuantity())
                        ))
                        .toList()
        );
    }

    public PaymentRefundResult refund(UUID refundRequestId, List<Claim> claims) {
        Claim firstClaim = claims.getFirst();
        if (firstClaim.isCancel()) {
            return paymentPort.requestRefund(createCancelRefundRequest(refundRequestId, claims, firstClaim));
        }
        return paymentPort.requestSellerRefund(createSellerRefundRequest(refundRequestId, claims, firstClaim));
    }

    private PaymentRefundRequest createCancelRefundRequest(UUID refundRequestId, List<Claim> claims, Claim firstClaim) {
        Order order = firstClaim.getOrderItem().getOrder();
        List<PaymentRefundLineRequest> refundLines = claims.stream()
                .map(Claim::getOrderItem)
                .map(PaymentRefundLineRequest::from)
                .toList();
        return new PaymentRefundRequest(
                order.getOrderId(),
                order.getBuyerId(),
                refundRequestId,
                findRefundType(order, claims),
                firstClaim.getReason(),
                refundLines
        );
    }

    private SellerRefundRequest createSellerRefundRequest(UUID refundRequestId, List<Claim> claims, Claim firstClaim) {
        Order order = firstClaim.getOrderItem().getOrder();
        List<UUID> orderItemIds = claims.stream()
                .map(claim -> claim.getOrderItem().getOrderItemId())
                .toList();
        return new SellerRefundRequest(
                order.getOrderId(),
                firstClaim.getSellerId(),
                refundRequestId,
                findRefundType(order, claims),
                firstClaim.getReason(),
                orderItemIds
        );
    }

    private PaymentRefundType findRefundType(Order order, List<Claim> claims) {
        return claims.size() == order.getItems().size() ? PaymentRefundType.FULL : PaymentRefundType.PARTIAL;
    }

    private void validate(Order order, PaymentResult result) {
        if (!result.orderId().equals(order.getOrderId())) {
            log.error("결제 응답 orderId 불일치. 요청={}, 응답={}", order.getOrderId(), result.orderId());
            throw new CustomException(ErrorCode.PAYMENT_FAILED);
        }

        if (result.status() != PaymentStatus.SUCCESS) {
            log.warn("결제 실패 orderId={}, 실패 이유={}", order.getOrderId(), result.reasonCode());
            throw new CustomException(ErrorCode.PAYMENT_FAILED);
        }

        if (result.paidAmount().compareTo(order.getTotalPrice()) != 0) {
            log.warn("결제 금액 불일치, 결제 해야할 금액={}, 결제된 금액={}", order.getTotalPrice(), result.paidAmount());
            throw new CustomException(ErrorCode.PAYMENT_FAILED);
        }
    }
}
