package com.goods.payment.infrastructure.client;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.goods.payment.common.exception.InvalidCardPaymentRequestException;
import com.goods.payment.common.exception.OrderNotPayableException;
import feign.FeignException;
import feign.Request;
import feign.Response;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

class OrderPaymentValidationGatewayImplTest {

    private final OrderClient orderClient = mock(OrderClient.class);
    private final OrderPaymentValidationGatewayImpl gateway =
            new OrderPaymentValidationGatewayImpl(orderClient, JsonMapper.builder().build());

    @Test
    void 주문이_결제_대기_상태가_아니면_결제할_수_없는_주문_예외를_던진다() {
        // given
        orderFailsWith(409, errorBody("ORDER_409_1"));

        // when, then
        assertThatThrownBy(() -> gateway.validate(UUID.randomUUID(), UUID.randomUUID(), 50_000))
                .isInstanceOf(OrderNotPayableException.class);
    }

    @Test
    void 기한만_지난_주문은_결제할_수_없는_주문으로_단정하지_않는다() {
        // given
        orderFailsWith(409, errorBody("ORDER_409_3"));

        // when, then
        assertThatThrownBy(() -> gateway.validate(UUID.randomUUID(), UUID.randomUUID(), 50_000))
                .isExactlyInstanceOf(InvalidCardPaymentRequestException.class);
    }

    @Test
    void 다른_오류_코드면_결제할_수_없는_주문으로_단정하지_않는다() {
        // given
        orderFailsWith(500, errorBody("COMMON_500"));

        // when, then
        assertThatThrownBy(() -> gateway.validate(UUID.randomUUID(), UUID.randomUUID(), 50_000))
                .isExactlyInstanceOf(InvalidCardPaymentRequestException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "<html>Bad Gateway</html>"})
    void 오류_본문을_읽을_수_없으면_결제할_수_없는_주문으로_단정하지_않는다(String body) {
        // given
        orderFailsWith(502, body);

        // when, then
        assertThatThrownBy(() -> gateway.validate(UUID.randomUUID(), UUID.randomUUID(), 50_000))
                .isExactlyInstanceOf(InvalidCardPaymentRequestException.class);
    }

    private String errorBody(String code) {
        return """
                {"success": false, "data": null, "error": {"code": "%s", "message": "오류"}}
                """.formatted(code);
    }

    private void orderFailsWith(int status, String body) {
        Request request = Request.create(
                Request.HttpMethod.POST, "/api/orders", Map.of(), null, StandardCharsets.UTF_8, null);
        Response response = Response.builder()
                .status(status)
                .request(request)
                .headers(Map.of())
                .body(body, StandardCharsets.UTF_8)
                .build();
        given(orderClient.validatePayment(any(), any()))
                .willThrow(FeignException.errorStatus("validatePayment", response));
    }
}
