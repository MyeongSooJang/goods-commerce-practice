package com.goods.payment.infrastructure.client;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.goods.payment.infrastructure.config.TossPaymentsProperties;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

@DisplayName("TossPaymentGatewayImpl 테스트")
class TossPaymentGatewayImplTest {

    private static final String BASE_URL = "https://toss.test";
    private static final String PAYMENT_KEY = "payment-key";
    private static final String CANCEL_RESPONSE = """
            {"paymentKey": "payment-key", "cancels": [{"cancelAmount": 22000, "canceledAt": "2026-01-01T12:00:00+09:00"}]}
            """;

    private MockRestServiceServer tossServer;
    private TossPaymentGatewayImpl tossPaymentGateway;

    @BeforeEach
    void setUp() {
        RestClient.Builder restClientBuilder = RestClient.builder();
        tossServer = MockRestServiceServer.bindTo(restClientBuilder).build();
        TossPaymentsProperties properties = new TossPaymentsProperties(BASE_URL, "client", "secret", "success", "fail", false);
        tossPaymentGateway = new TossPaymentGatewayImpl(restClientBuilder, properties);
    }

    @Test
    @DisplayName("같은 결제를 다른 환불로 두 번 취소하면 멱등 키가 서로 다르다")
    void 같은_결제를_다른_환불로_두_번_취소하면_멱등_키가_서로_다르다() {
        // given
        UUID firstRefundId = UUID.randomUUID();
        UUID secondRefundId = UUID.randomUUID();
        expectCancelWithIdempotencyKey("cancel-" + firstRefundId);
        expectCancelWithIdempotencyKey("cancel-" + secondRefundId);

        // when
        tossPaymentGateway.cancel(PAYMENT_KEY, "단순 변심", BigDecimal.valueOf(22_000), firstRefundId);
        tossPaymentGateway.cancel(PAYMENT_KEY, "단순 변심", BigDecimal.valueOf(22_000), secondRefundId);

        // then
        tossServer.verify();
    }

    @Test
    @DisplayName("같은 환불을 다시 취소하면 같은 멱등 키를 보낸다")
    void 같은_환불을_다시_취소하면_같은_멱등_키를_보낸다() {
        // given
        UUID refundId = UUID.randomUUID();
        expectCancelWithIdempotencyKey("cancel-" + refundId);
        expectCancelWithIdempotencyKey("cancel-" + refundId);

        // when
        tossPaymentGateway.cancel(PAYMENT_KEY, "단순 변심", BigDecimal.valueOf(22_000), refundId);
        tossPaymentGateway.cancel(PAYMENT_KEY, "단순 변심", BigDecimal.valueOf(22_000), refundId);

        // then
        tossServer.verify();
    }

    private void expectCancelWithIdempotencyKey(String idempotencyKey) {
        tossServer.expect(requestTo(BASE_URL + "/v1/payments/" + PAYMENT_KEY + "/cancel"))
                .andExpect(header("Idempotency-Key", idempotencyKey))
                .andRespond(withSuccess(CANCEL_RESPONSE, MediaType.APPLICATION_JSON));
    }
}
