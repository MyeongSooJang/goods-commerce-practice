package com.goods.payment.infrastructure.client;

import com.goods.payment.common.exception.InvalidCardPaymentRequestException;
import com.goods.payment.common.exception.OrderNotPayableException;
import com.goods.payment.domain.service.OrderPaymentValidationData;
import com.goods.payment.domain.service.OrderPaymentValidationItemData;
import com.goods.payment.domain.service.OrderPaymentValidationGateway;
import com.goods.payment.infrastructure.client.dto.request.OrderPaymentValidationRequest;
import com.goods.payment.infrastructure.client.dto.response.OrderApiResponse;
import com.goods.payment.infrastructure.client.dto.response.OrderPaymentValidationResponse;
import feign.FeignException;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Component
public class OrderPaymentValidationGatewayImpl implements OrderPaymentValidationGateway {

    private final OrderClient orderClient;
    private final ObjectMapper objectMapper;

    public OrderPaymentValidationGatewayImpl(OrderClient orderClient,
                                             ObjectMapper objectMapper)
    {
        this.orderClient = orderClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public OrderPaymentValidationData validate(UUID orderId, UUID buyerId, long amount) {
        try {
            var response = orderClient.validatePayment(
                    orderId,
                    new OrderPaymentValidationRequest(buyerId, amount)
            );
            if (response == null) {
                throw new InvalidCardPaymentRequestException("주문 서비스 결제 검증 응답이 비어 있습니다.");
            }
            if (!response.success()) {
                String message = response.error() != null && response.error().message() != null
                        ? response.error().message()
                        : "주문 서비스 결제 검증에 실패했습니다.";
                throw new InvalidCardPaymentRequestException("주문 서비스 결제 검증에 실패했습니다. " + message);
            }
            if (response.data() == null) {
                throw new InvalidCardPaymentRequestException("주문 서비스 결제 검증 응답 데이터가 비어 있습니다.");
            }

            List<OrderPaymentValidationItemData> orderItems = response.data().items() == null
                    ? Collections.emptyList()
                    : response.data().items().stream()
                            .map(orderItem -> new OrderPaymentValidationItemData(
                                    orderItem.orderItemId(),
                                    orderItem.sellerId(),
                                    orderItem.lineAmount()
                            ))
                            .toList();

            return new OrderPaymentValidationData(orderItems);
        } catch (FeignException e) {
            String message = "주문 서비스 결제 검증 호출에 실패했습니다. status=%s body=%s"
                    .formatted(e.status(), e.contentUTF8());
            if (isOrderNotPayable(e)) {
                throw new OrderNotPayableException(message, e);
            }
            throw new InvalidCardPaymentRequestException(message, e);
        } catch (RuntimeException e) {
            if (e instanceof InvalidCardPaymentRequestException) {
                throw e;
            }
            throw new InvalidCardPaymentRequestException("주문 결제 검증 중 오류가 발생했습니다.", e);
        }
    }

    private boolean isOrderNotPayable(FeignException exception) {
        try {
            OrderApiResponse<Object> response = objectMapper.readValue(
                    exception.contentUTF8(),
                    new TypeReference<>() {});
            return response != null && response.error() != null && response.error().isNotPayable();
        } catch (JacksonException unreadableBody) {
            return false;
        }
    }
}
