package com.goods.payment.infrastructure.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.goods.payment.common.exception.PaymentGatewayRejectedException;
import com.goods.payment.common.exception.PaymentGatewayException;
import com.goods.payment.domain.model.TossPayment;
import com.goods.payment.infrastructure.config.TossPaymentsProperties;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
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
        tossPaymentGateway.cancel(PAYMENT_KEY, "단순 변심", 22_000L, firstRefundId);
        tossPaymentGateway.cancel(PAYMENT_KEY, "단순 변심", 22_000L, secondRefundId);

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
        tossPaymentGateway.cancel(PAYMENT_KEY, "단순 변심", 22_000L, refundId);
        tossPaymentGateway.cancel(PAYMENT_KEY, "단순 변심", 22_000L, refundId);

        // then
        tossServer.verify();
    }

    @Test
    @DisplayName("결제 조회는 정상 취소(DONE)된 금액만 합산한다")
    void 결제_조회는_정상_취소된_금액만_합산한다() {
        // given
        tossServer.expect(requestTo(BASE_URL + "/v1/payments/" + PAYMENT_KEY))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {
                          "paymentKey": "payment-key",
                          "status": "PARTIAL_CANCELED",
                          "cancels": [
                            {"cancelAmount": 22000, "canceledAt": "2026-01-01T12:00:00+09:00", "transactionKey": "t1", "cancelStatus": "DONE"},
                            {"cancelAmount": 5000, "canceledAt": "2026-01-02T12:00:00+09:00", "transactionKey": "t2", "cancelStatus": "DONE"},
                            {"cancelAmount": 9000, "canceledAt": "2026-01-03T12:00:00+09:00", "transactionKey": "t3", "cancelStatus": "ABORTED"}
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        // when
        TossPayment payment = tossPaymentGateway.findPayment(PAYMENT_KEY);

        // then
        assertThat(payment.cancels()).hasSize(3);
        assertThat(payment.findCanceledAmount()).isEqualTo(27_000L);
        assertThat(payment.cancels().get(0).transactionKey()).isEqualTo("t1");
        assertThat(payment.cancels().get(0).canceledAt()).isEqualTo(LocalDateTime.of(2026, 1, 1, 12, 0));
    }

    @Test
    @DisplayName("취소된 적 없는 결제는 취소 금액이 0이다")
    void 취소된_적_없는_결제는_취소_금액이_0이다() {
        // given
        tossServer.expect(requestTo(BASE_URL + "/v1/payments/" + PAYMENT_KEY))
                .andRespond(withSuccess("""
                        {"paymentKey": "payment-key", "status": "DONE", "cancels": null}
                        """, MediaType.APPLICATION_JSON));

        // when
        TossPayment payment = tossPaymentGateway.findPayment(PAYMENT_KEY);

        // then
        assertThat(payment.cancels()).isEmpty();
        assertThat(payment.findCanceledAmount()).isZero();
    }

    @Test
    @DisplayName("결제 조회에 실패하면 PaymentGatewayException으로 감싼다")
    void 결제_조회에_실패하면_게이트웨이_예외로_감싼다() {
        // given
        tossServer.expect(requestTo(BASE_URL + "/v1/payments/" + PAYMENT_KEY))
                .andRespond(withStatus(HttpStatus.NOT_FOUND)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\": \"NOT_FOUND_PAYMENT\"}"));

        // when & then
        assertThatThrownBy(() -> tossPaymentGateway.findPayment(PAYMENT_KEY))
                .isInstanceOf(PaymentGatewayException.class);
    }

    @Test
    @DisplayName("토스가 요청을 거절하면 확정된 거절 예외를 던진다")
    void 토스가_요청을_거절하면_확정된_거절_예외를_던진다() {
        // given
        UUID refundId = UUID.randomUUID();
        expectCancelFailure(HttpStatus.BAD_REQUEST, "{\"code\":\"INVALID_REFUND_AMOUNT\",\"message\":\"x\"}");

        // when, then
        assertThatThrownBy(() -> tossPaymentGateway.cancel(PAYMENT_KEY, "단순 변심", 22_000L, refundId))
                .isInstanceOf(PaymentGatewayRejectedException.class);
    }

    @Test
    @DisplayName("이미 취소된 결제 응답은 확정된 거절이 아니다")
    void 이미_취소된_결제_응답은_확정된_거절이_아니다() {
        // given
        UUID refundId = UUID.randomUUID();
        expectCancelFailure(HttpStatus.BAD_REQUEST, "{\"code\":\"ALREADY_CANCELED_PAYMENT\",\"message\":\"x\"}");

        // when, then
        assertThatThrownBy(() -> tossPaymentGateway.cancel(PAYMENT_KEY, "단순 변심", 22_000L, refundId))
                .isInstanceOf(PaymentGatewayException.class)
                .isNotInstanceOf(PaymentGatewayRejectedException.class);
    }

    @Test
    @DisplayName("토스 서버 오류는 확정된 거절이 아니다")
    void 토스_서버_오류는_확정된_거절이_아니다() {
        // given
        UUID refundId = UUID.randomUUID();
        expectCancelFailure(HttpStatus.INTERNAL_SERVER_ERROR, "{}");

        // when, then
        assertThatThrownBy(() -> tossPaymentGateway.cancel(PAYMENT_KEY, "단순 변심", 22_000L, refundId))
                .isInstanceOf(PaymentGatewayException.class)
                .isNotInstanceOf(PaymentGatewayRejectedException.class);
    }

    private void expectCancelFailure(HttpStatus status, String body) {
        tossServer.expect(requestTo(BASE_URL + "/v1/payments/" + PAYMENT_KEY + "/cancel"))
                .andRespond(withStatus(status).body(body).contentType(MediaType.APPLICATION_JSON));
    }

    private void expectCancelWithIdempotencyKey(String idempotencyKey) {
        tossServer.expect(requestTo(BASE_URL + "/v1/payments/" + PAYMENT_KEY + "/cancel"))
                .andExpect(header("Idempotency-Key", idempotencyKey))
                .andRespond(withSuccess(CANCEL_RESPONSE, MediaType.APPLICATION_JSON));
    }
}
