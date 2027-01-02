package com.goods.payment.infrastructure.client;

import com.goods.payment.infrastructure.config.JacksonConfig;
import com.goods.payment.domain.service.TossPaymentCancellation;
import com.goods.payment.domain.service.TossPaymentConfirmation;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.goods.payment.common.exception.PaymentGatewayRejectedException;
import com.goods.payment.common.exception.PaymentGatewayException;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.model.TossPayment;
import com.goods.payment.domain.service.TossPaymentGateway;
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
        tossPaymentGateway = new TossPaymentGatewayImpl(restClientBuilder, properties, new JacksonConfig().objectMapper());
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
        assertThat(payment.findCanceledAmount()).isEqualTo(new Money(27_000L));
        assertThat(payment.cancels().get(0).transactionKey()).isEqualTo("t1");
        assertThat(payment.cancels().get(0).canceledAt()).isEqualTo(LocalDateTime.of(2026, 1, 1, 12, 0));
    }

    @Test
    @DisplayName("결제 조회는 상태와 승인 정보를 secret을 뺀 원문과 함께 돌려준다")
    void 결제_조회는_상태와_승인_정보를_원문과_함께_돌려준다() {
        // given
        tossServer.expect(requestTo(BASE_URL + "/v1/payments/" + PAYMENT_KEY))
                .andRespond(withSuccess("""
                        {"paymentKey": "payment-key", "status": "DONE", "orderId": "order-1", "totalAmount": 22000,
                         "approvedAt": "2026-01-01T12:00:00+09:00", "method": "카드", "secret": "ps_secret_value"}
                        """, MediaType.APPLICATION_JSON));

        // when
        TossPayment payment = tossPaymentGateway.findPayment(PAYMENT_KEY);

        // then
        assertThat(payment.isApproved()).isTrue();
        assertThat(payment.orderId()).isEqualTo("order-1");
        assertThat(payment.totalAmount()).isEqualTo(22_000L);
        assertThat(payment.approvedAt()).isEqualTo(LocalDateTime.of(2026, 1, 1, 12, 0));
        assertThat(payment.rawResponse()).doesNotContain("ps_secret_value");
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
        assertThat(payment.findCanceledAmount()).isEqualTo(Money.ZERO);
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

    @Test
    @DisplayName("승인 응답은 secret을 뺀 원문과 함께 돌려준다")
    void 승인_응답은_secret을_뺀_원문과_함께_돌려준다() {
        // given
        tossServer.expect(requestTo(BASE_URL + "/v1/payments/confirm"))
                .andRespond(withSuccess("""
                        {"paymentKey": "payment-key", "orderId": "order-1", "totalAmount": 22000,
                         "approvedAt": "2026-01-01T12:00:00+09:00", "method": "카드", "secret": "ps_secret_value",
                         "card": {"company": "현대"}}
                        """, MediaType.APPLICATION_JSON));

        // when
        TossPaymentConfirmation confirmation = tossPaymentGateway.confirm(PAYMENT_KEY, "order-1", 22_000L);

        // then
        assertThat(confirmation.approvedAmount()).isEqualTo(22_000L);
        assertThat(confirmation.cardCompany()).isEqualTo("현대");
        assertThat(confirmation.rawResponse()).contains("\"totalAmount\":22000").contains("현대");
        assertThat(confirmation.rawResponse()).doesNotContain("secret").doesNotContain("ps_secret_value");
    }

    @Test
    @DisplayName("승인 금액에 소수점이 있으면 승인 응답으로 인정하지 않는다")
    void 승인_금액에_소수점이_있으면_승인_응답으로_인정하지_않는다() {
        // given
        tossServer.expect(requestTo(BASE_URL + "/v1/payments/confirm"))
                .andRespond(withSuccess("""
                        {"paymentKey": "payment-key", "orderId": "order-1", "totalAmount": 22000.5,
                         "approvedAt": "2026-01-01T12:00:00+09:00", "method": "카드"}
                        """, MediaType.APPLICATION_JSON));

        // when & then
        assertThatThrownBy(() -> tossPaymentGateway.confirm(PAYMENT_KEY, "order-1", 22_000L))
                .isInstanceOf(PaymentGatewayException.class)
                .isNotInstanceOf(PaymentGatewayRejectedException.class);
    }

    @Test
    @DisplayName("취소 금액에 소수점이 있으면 취소 응답으로 인정하지 않는다")
    void 취소_금액에_소수점이_있으면_취소_응답으로_인정하지_않는다() {
        // given
        tossServer.expect(requestTo(BASE_URL + "/v1/payments/" + PAYMENT_KEY + "/cancel"))
                .andRespond(withSuccess("""
                        {"paymentKey": "payment-key",
                         "cancels": [{"cancelAmount": 22000.5, "canceledAt": "2026-01-01T12:00:00+09:00"}]}
                        """, MediaType.APPLICATION_JSON));

        // when & then
        assertThatThrownBy(() -> tossPaymentGateway.cancel(PAYMENT_KEY, "단순 변심", 22_000L, UUID.randomUUID()))
                .isInstanceOf(PaymentGatewayException.class)
                .isNotInstanceOf(PaymentGatewayRejectedException.class);
    }

    @Test
    @DisplayName("취소 응답은 secret을 뺀 원문과 함께 돌려준다")
    void 취소_응답은_secret을_뺀_원문과_함께_돌려준다() {
        // given
        tossServer.expect(requestTo(BASE_URL + "/v1/payments/" + PAYMENT_KEY + "/cancel"))
                .andRespond(withSuccess("""
                        {"paymentKey": "payment-key", "secret": "ps_secret_value",
                         "cancels": [{"cancelAmount": 22000, "canceledAt": "2026-01-01T12:00:00+09:00"}]}
                        """, MediaType.APPLICATION_JSON));

        // when
        TossPaymentCancellation cancellation =
                tossPaymentGateway.cancel(PAYMENT_KEY, "단순 변심", 22_000L, UUID.randomUUID());

        // then
        assertThat(cancellation.canceledAmount()).isEqualTo(22_000L);
        assertThat(cancellation.rawResponse()).contains("\"cancelAmount\":22000");
        assertThat(cancellation.rawResponse()).doesNotContain("ps_secret_value");
    }

    @Test
    @DisplayName("승인이 거절되면 HTTP 상태와 응답 본문을 예외에 담는다")
    void 승인이_거절되면_HTTP_상태와_응답_본문을_예외에_담는다() {
        // given
        tossServer.expect(requestTo(BASE_URL + "/v1/payments/confirm"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"REJECT_CARD_COMPANY\",\"message\":\"한도 초과\"}"));

        // when & then
        assertThatThrownBy(() -> tossPaymentGateway.confirm(PAYMENT_KEY, "order-1", 22_000L))
                .isInstanceOfSatisfying(PaymentGatewayException.class, exception -> {
                    assertThat(exception.hasResponse()).isTrue();
                    assertThat(exception.getHttpStatus()).isEqualTo(400);
                    assertThat(exception.getResponseBody()).contains("REJECT_CARD_COMPANY");
                });
    }

    @Test
    @DisplayName("JSON이 아닌 오류 응답은 JSON 문자열로 감싸 저장할 수 있게 한다")
    void JSON이_아닌_오류_응답은_JSON_문자열로_감싼다() {
        // given
        tossServer.expect(requestTo(BASE_URL + "/v1/payments/confirm"))
                .andRespond(withStatus(HttpStatus.BAD_GATEWAY)
                        .contentType(MediaType.TEXT_HTML)
                        .body("<html>bad gateway</html>"));

        // when & then
        assertThatThrownBy(() -> tossPaymentGateway.confirm(PAYMENT_KEY, "order-1", 22_000L))
                .isInstanceOfSatisfying(PaymentGatewayException.class, exception -> {
                    assertThat(exception.getHttpStatus()).isEqualTo(502);
                    assertThat(exception.getResponseBody()).isEqualTo("\"<html>bad gateway</html>\"");
                });
    }

    @Test
    @DisplayName("응답을 받지 못한 호출은 응답 정보가 없다")
    void 응답을_받지_못한_호출은_응답_정보가_없다() {
        // given
        tossServer.expect(requestTo(BASE_URL + "/v1/payments/confirm"))
                .andRespond(withSuccess("", MediaType.APPLICATION_JSON));

        // when & then
        assertThatThrownBy(() -> tossPaymentGateway.confirm(PAYMENT_KEY, "order-1", 22_000L))
                .isInstanceOfSatisfying(PaymentGatewayException.class,
                        exception -> assertThat(exception.hasResponse()).isFalse());
    }

    @Test
    @DisplayName("승인이 4xx로 거절되면 확정된 거절 예외를 던진다")
    void 승인이_4xx로_거절되면_확정된_거절_예외를_던진다() {
        // given
        expectConfirmFailure(HttpStatus.BAD_REQUEST, "{\"code\":\"REJECT_CARD_COMPANY\"}");

        // when & then
        assertThatThrownBy(() -> tossPaymentGateway.confirm(PAYMENT_KEY, "order-1", 22_000L))
                .isInstanceOf(PaymentGatewayRejectedException.class);
    }

    @Test
    @DisplayName("이미 처리된 결제 응답은 확정된 거절이 아니다")
    void 이미_처리된_결제_응답은_확정된_거절이_아니다() {
        // given
        expectConfirmFailure(HttpStatus.BAD_REQUEST, "{\"code\":\"ALREADY_PROCESSED_PAYMENT\"}");

        // when & then
        assertThatThrownBy(() -> tossPaymentGateway.confirm(PAYMENT_KEY, "order-1", 22_000L))
                .isInstanceOf(PaymentGatewayException.class)
                .isNotInstanceOf(PaymentGatewayRejectedException.class);
    }

    @Test
    @DisplayName("승인 중 서버 오류나 429는 확정된 거절이 아니다")
    void 승인_중_서버_오류나_429는_확정된_거절이_아니다() {
        // given
        expectConfirmFailure(HttpStatus.INTERNAL_SERVER_ERROR, "{}");
        expectConfirmFailure(HttpStatus.TOO_MANY_REQUESTS, "{}");

        // when & then
        for (int attempt = 0; attempt < 2; attempt++) {
            assertThatThrownBy(() -> tossPaymentGateway.confirm(PAYMENT_KEY, "order-1", 22_000L))
                    .isInstanceOf(PaymentGatewayException.class)
                    .isNotInstanceOf(PaymentGatewayRejectedException.class);
        }
    }

    private void expectConfirmFailure(HttpStatus status, String body) {
        tossServer.expect(requestTo(BASE_URL + "/v1/payments/confirm"))
                .andRespond(withStatus(status).body(body).contentType(MediaType.APPLICATION_JSON));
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
