package com.goods.payment.infrastructure.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.goods.payment.domain.entity.PgPaymentRecord;
import com.goods.payment.domain.enumtype.PgCallType;
import com.goods.payment.domain.repository.PgPaymentRecordRepository;
import com.goods.payment.domain.service.CardConfirmResultEventPublisher;
import com.goods.payment.domain.service.OrderPaymentValidationGateway;
import com.goods.payment.domain.service.OrderRefundNotificationGateway;
import com.goods.payment.domain.service.TossPaymentGateway;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
class PgPaymentRecordRepositoryTest {

    private static final LocalDateTime RECORDED_AT = LocalDateTime.of(2026, 12, 15, 10, 0);

    @Autowired
    private PgPaymentRecordRepository pgPaymentRecordRepository;

    @MockitoBean
    private TossPaymentGateway tossPaymentGateway;

    @MockitoBean
    private OrderPaymentValidationGateway orderPaymentValidationGateway;

    @MockitoBean
    private OrderRefundNotificationGateway orderRefundNotificationGateway;

    @MockitoBean
    private CardConfirmResultEventPublisher cardConfirmResultEventPublisher;

    @Test
    void 토스_응답_원문을_JSON으로_저장하고_결제_키로_조회할_수_있다() {
        String paymentKey = "record-test-" + UUID.randomUUID();
        String responseBody = "{\"paymentKey\":\"" + paymentKey + "\",\"totalAmount\":22000,\"card\":{\"company\":\"현대\"}}";
        pgPaymentRecordRepository.save(PgPaymentRecord.create(
                UUID.randomUUID(),
                paymentKey,
                "order-1",
                PgCallType.CONFIRM,
                200,
                responseBody,
                RECORDED_AT
        ));

        List<PgPaymentRecord> records = pgPaymentRecordRepository.findByPaymentKey(paymentKey);

        assertThat(records).hasSize(1);
        PgPaymentRecord record = records.get(0);
        assertThat(record.getCallType()).isEqualTo(PgCallType.CONFIRM);
        assertThat(record.getHttpStatus()).isEqualTo(200);
        assertThat(record.getResponseBody()).contains("\"totalAmount\": 22000").contains("현대");
    }

    @Test
    void 같은_결제_키의_기록은_받은_시각_순으로_조회된다() {
        String paymentKey = "record-test-" + UUID.randomUUID();
        pgPaymentRecordRepository.save(record(paymentKey, PgCallType.CANCEL, 400, RECORDED_AT.plusMinutes(5)));
        pgPaymentRecordRepository.save(record(paymentKey, PgCallType.CONFIRM, 200, RECORDED_AT));

        List<PgPaymentRecord> records = pgPaymentRecordRepository.findByPaymentKey(paymentKey);

        assertThat(records).extracting(PgPaymentRecord::getCallType)
                .containsExactly(PgCallType.CONFIRM, PgCallType.CANCEL);
        assertThat(records).extracting(PgPaymentRecord::getHttpStatus)
                .containsExactly(200, 400);
    }

    private PgPaymentRecord record(String paymentKey, PgCallType callType, int httpStatus, LocalDateTime recordedAt) {
        return PgPaymentRecord.create(
                UUID.randomUUID(),
                paymentKey,
                "order-1",
                callType,
                httpStatus,
                "{\"code\":\"X\"}",
                recordedAt
        );
    }
}
