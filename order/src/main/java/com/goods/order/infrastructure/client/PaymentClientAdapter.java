package com.goods.order.infrastructure.client;

import com.goods.order.application.port.PaymentPort;
import com.goods.order.application.port.dto.request.PaymentRefundRequest;
import com.goods.order.application.port.dto.request.SellerRefundRequest;
import com.goods.order.application.port.dto.response.PaymentRefundResult;
import com.goods.order.application.port.dto.request.PaymentRequest;
import com.goods.order.application.port.dto.response.PaymentResult;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.enumtype.PaymentStatus;
import com.goods.order.infrastructure.client.dto.request.ExternalOrderLineRequest;
import com.goods.order.infrastructure.client.dto.request.ExternalPaymentRefundLineRequest;
import com.goods.order.infrastructure.client.dto.request.ExternalPaymentRefundRequest;
import com.goods.order.infrastructure.client.dto.request.ExternalPaymentRequest;
import com.goods.order.infrastructure.client.dto.request.ExternalSellerRefundLineRequest;
import com.goods.order.infrastructure.client.dto.request.ExternalSellerRefundRequest;
import com.goods.order.infrastructure.client.dto.response.PaymentRefundResultResponse;
import com.goods.order.infrastructure.client.dto.response.PaymentResultResponse;
import com.goods.order.presentation.dto.response.ApiResponse;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.function.Supplier;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentClientAdapter implements PaymentPort {

    private final PaymentClient paymentClient;

    @Override
    public PaymentResult requestPayment(PaymentRequest request) {
        try {
            ExternalPaymentRequest externalRequest = toExternalRequest(request);
            PaymentResultResponse response = paymentClient.requestPayment(externalRequest).data();

            return toPaymentResult(response);
        } catch (Exception e) {
            throw new CustomException(ErrorCode.PAYMENT_FAILED);
        }
    }

    @Override
    public PaymentRefundResult requestRefund(PaymentRefundRequest request) {
        ExternalPaymentRefundRequest externalRequest = createExternalRefundRequest(request);
        return requestRefund(request.orderId(), () -> paymentClient.requestRefund(externalRequest));
    }

    @Override
    public PaymentRefundResult requestSellerRefund(SellerRefundRequest request) {
        ExternalSellerRefundRequest externalRequest = toExternalSellerRefundRequest(request);
        return requestRefund(request.orderId(), () -> paymentClient.requestSellerRefund(externalRequest));
    }

    private PaymentRefundResult requestRefund(
            UUID orderId,
            Supplier<ApiResponse<PaymentRefundResultResponse>> refundCall
    ) {
        try {
            return refundCall.get().data().createRefundResult();
        } catch (FeignException e) {
            if (isRejected(e)) {
                log.warn("payment가 환불 요청을 거절했습니다. orderId={}, status={}, body={}",
                        orderId, e.status(), e.contentUTF8());
                return PaymentRefundResult.createFailed(orderId);
            }
            log.error("환불 결과를 알 수 없어 처리 중으로 둡니다. orderId={}, status={}", orderId, e.status(), e);
            return PaymentRefundResult.createProcessing(orderId);
        } catch (RuntimeException e) {
            log.error("환불 결과를 알 수 없어 처리 중으로 둡니다. orderId={}", orderId, e);
            return PaymentRefundResult.createProcessing(orderId);
        }
    }

    private boolean isRejected(FeignException exception) {
        int status = exception.status();
        return status >= 400 && status < 500 && status != 408 && status != 429;
    }

    private ExternalSellerRefundRequest toExternalSellerRefundRequest(SellerRefundRequest request) {
        return new ExternalSellerRefundRequest(
                request.orderId(),
                request.sellerMemberId(),
                request.orderCancelRequestId(),
                request.refundType(),
                request.reason(),
                request.orderItemIds().stream()
                        .map(ExternalSellerRefundLineRequest::new)
                        .toList(),
                request.auctionId(),
                request.auctionDepositHandling()
        );
    }

    private ExternalPaymentRequest toExternalRequest(PaymentRequest request) {
        return new ExternalPaymentRequest(
                request.orderId(),
                request.buyerId(),
                request.totalPrice(),
                request.requestedAt(),
                request.paymentRequestOrderLines().stream()
                        .map(line -> new ExternalOrderLineRequest(
                                line.orderItemId(),
                                line.sellerId(),
                                line.unitPriceSnapshot(),
                                line.quantity(),
                                line.lineTotalPrice()
                        ))
                        .toList()
        );
    }

    private PaymentResult toPaymentResult(PaymentResultResponse response) {
        return new PaymentResult(
                response.orderId(),
                response.amount(),
                PaymentStatus.from(response.status()),
                response.reasonCode()
        );
    }

    private ExternalPaymentRefundRequest createExternalRefundRequest(PaymentRefundRequest request) {
        return new ExternalPaymentRefundRequest(
                request.orderId(),
                request.buyerMemberId(),
                request.orderCancelRequestId(),
                request.refundType(),
                request.reason(),
                request.items().stream()
                        .map(ExternalPaymentRefundLineRequest::from)
                        .toList(),
                request.auctionId(),
                request.auctionDepositHandling()
        );
    }
}
