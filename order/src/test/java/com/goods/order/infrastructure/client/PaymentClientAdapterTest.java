package com.goods.order.infrastructure.client;

import com.goods.order.application.port.dto.request.PaymentRefundRequest;
import com.goods.order.application.port.dto.request.PaymentRequest;
import com.goods.order.application.port.dto.request.PaymentRequestOrderLine;
import com.goods.order.application.port.dto.response.PaymentRefundResult;
import com.goods.order.domain.enumtype.PaymentRefundType;
import com.goods.order.domain.enumtype.RefundStatus;
import com.goods.order.infrastructure.client.dto.request.ExternalPaymentRequest;
import com.goods.order.infrastructure.client.dto.response.PaymentResultResponse;
import com.goods.order.presentation.dto.response.ApiResponse;
import feign.Request;
import feign.RetryableException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class PaymentClientAdapterTest {

    private static final Request REQUEST = Request.create(Request.HttpMethod.POST, "/cancellations", Map.of(), null, null, null);

    @Mock
    private PaymentClient paymentClient;

    @InjectMocks
    private PaymentClientAdapter paymentClientAdapter;

    @ParameterizedTest
    @CsvSource({"400,FAILED", "404,FAILED", "409,FAILED", "408,PROCESSING", "429,PROCESSING", "500,PROCESSING", "502,PROCESSING"})
    void 명확히_거절된_환불만_실패로_보고_나머지는_처리_중으로_본다(int httpStatus, RefundStatus expected) {
        // given
        given(paymentClient.requestRefund(any())).willThrow(new TestFeignException(httpStatus));

        // when
        PaymentRefundResult result = paymentClientAdapter.requestRefund(refundRequest());

        // then
        assertThat(result.status()).isEqualTo(expected);
    }

    @Test
    void 응답_시간이_초과되면_처리_중으로_본다() {
        // given
        given(paymentClient.requestRefund(any()))
                .willThrow(new RetryableException(-1, "Read timed out", Request.HttpMethod.POST, (Long) null, REQUEST));

        // when
        PaymentRefundResult result = paymentClientAdapter.requestRefund(refundRequest());

        // then
        assertThat(result.status()).isEqualTo(RefundStatus.PROCESSING);
    }

    @Test
    void 결제_금액은_payment가_받을_수_있는_원_단위_정수로_보낸다() {
        // given
        BigDecimal price = new BigDecimal("6900.00");
        PaymentRequestOrderLine line = new PaymentRequestOrderLine(UUID.randomUUID(), UUID.randomUUID(), price, 1, price);
        given(paymentClient.requestPayment(any()))
                .willReturn(ApiResponse.success(new PaymentResultResponse(UUID.randomUUID(), price, "SUCCESS", null)));

        // when
        paymentClientAdapter.requestPayment(
                new PaymentRequest(UUID.randomUUID(), UUID.randomUUID(), price, Instant.now(), List.of(line)));

        // then
        ArgumentCaptor<ExternalPaymentRequest> request = ArgumentCaptor.forClass(ExternalPaymentRequest.class);
        verify(paymentClient).requestPayment(request.capture());
        assertThat(request.getValue().totalPrice()).hasToString("6900");
        assertThat(request.getValue().orderLines().getFirst().unitPriceSnapshot()).hasToString("6900");
        assertThat(request.getValue().orderLines().getFirst().lineTotalPrice()).hasToString("6900");
    }

    private PaymentRefundRequest refundRequest() {
        return new PaymentRefundRequest(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), PaymentRefundType.FULL, "변심", List.of(), null, null);
    }
}
