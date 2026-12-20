package com.goods.payment.domain.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.goods.payment.common.exception.PaymentGatewayException;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("PgPaymentRecord 테스트")
class PgPaymentRecordTest {

    private final LocalDateTime now = LocalDateTime.of(2026, 1, 1, 10, 0);

    @Test
    @DisplayName("PG 응답이 있는 예외면 기록을 만든다")
    void createIfResponded_withResponse_createsRecord() {
        PaymentGatewayException exception = new PaymentGatewayException("rejected", 400, "{\"code\":\"REJECT\"}", null);

        var record = PgPaymentRecord.createIfResponded(UUID.randomUUID(), "key", "order-1", exception, now);

        assertThat(record).isPresent();
        assertThat(record.get().getHttpStatus()).isEqualTo(400);
        assertThat(record.get().getResponseBody()).isEqualTo("{\"code\":\"REJECT\"}");
    }

    @Test
    @DisplayName("PG 응답이 없는 예외면 기록을 만들지 않는다")
    void createIfResponded_withoutResponse_returnsEmpty() {
        PaymentGatewayException exception = new PaymentGatewayException("timeout");

        assertThat(PgPaymentRecord.createIfResponded(UUID.randomUUID(), "key", "order-1", exception, now)).isEmpty();
    }
}
