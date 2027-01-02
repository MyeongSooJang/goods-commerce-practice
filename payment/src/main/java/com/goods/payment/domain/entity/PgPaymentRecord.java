package com.goods.payment.domain.entity;

import com.goods.payment.common.exception.PaymentGatewayException;
import com.goods.payment.domain.enumtype.PgCallType;
import com.goods.payment.domain.model.TossPayment;
import com.goods.payment.domain.service.TossPaymentCancellation;
import com.goods.payment.domain.service.TossPaymentConfirmation;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Getter
@Entity
@Table(name = "pg_payment_record", schema = "payment")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PgPaymentRecord extends AssignedIdEntity {

    private static final int SUCCESS_HTTP_STATUS = 200;

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "payment_key", nullable = false, updatable = false, length = 200)
    private String paymentKey;

    @Column(name = "order_id", nullable = false, updatable = false, length = 100)
    private String orderId;

    @Enumerated(EnumType.STRING)
    @Column(name = "call_type", nullable = false, updatable = false, length = 30)
    private PgCallType callType;

    @Column(name = "http_status", nullable = false, updatable = false)
    private int httpStatus;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "response_body", nullable = false, updatable = false, columnDefinition = "jsonb")
    private String responseBody;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private LocalDateTime recordedAt;

    private PgPaymentRecord(UUID id,
                            String paymentKey,
                            String orderId,
                            PgCallType callType,
                            int httpStatus,
                            String responseBody,
                            LocalDateTime recordedAt)
    {
        this.id = Objects.requireNonNull(id);
        this.paymentKey = Objects.requireNonNull(paymentKey);
        this.orderId = Objects.requireNonNull(orderId);
        this.callType = Objects.requireNonNull(callType);
        this.httpStatus = httpStatus;
        this.responseBody = Objects.requireNonNull(responseBody);
        this.recordedAt = Objects.requireNonNull(recordedAt);
    }

    public static PgPaymentRecord create(UUID id,
                                         String paymentKey,
                                         String orderId,
                                         PgCallType callType,
                                         int httpStatus,
                                         String responseBody,
                                         LocalDateTime recordedAt)
    {
        return new PgPaymentRecord(id, paymentKey, orderId, callType, httpStatus, responseBody, recordedAt);
    }

    public static PgPaymentRecord create(UUID id,
                                         TossPaymentConfirmation confirmation,
                                         LocalDateTime recordedAt)
    {
        return new PgPaymentRecord(
                id,
                confirmation.paymentKey(),
                confirmation.orderId(),
                PgCallType.CONFIRM,
                SUCCESS_HTTP_STATUS,
                confirmation.rawResponse(),
                recordedAt);
    }

    public static PgPaymentRecord create(UUID id,
                                         String orderId,
                                         TossPayment tossPayment,
                                         LocalDateTime recordedAt)
    {
        return new PgPaymentRecord(
                id,
                tossPayment.paymentKey(),
                orderId,
                PgCallType.LOOKUP,
                SUCCESS_HTTP_STATUS,
                tossPayment.rawResponse(),
                recordedAt);
    }

    public static PgPaymentRecord create(UUID id,
                                         String orderId,
                                         TossPaymentCancellation cancellation,
                                         LocalDateTime recordedAt)
    {
        return new PgPaymentRecord(
                id,
                cancellation.paymentKey(),
                orderId,
                PgCallType.CANCEL,
                SUCCESS_HTTP_STATUS,
                cancellation.rawResponse(),
                recordedAt);
    }

    public static PgPaymentRecord create(UUID id,
                                         String paymentKey,
                                         String orderId,
                                         PaymentGatewayException exception,
                                         LocalDateTime recordedAt)
    {
        return new PgPaymentRecord(
                id,
                paymentKey,
                orderId,
                PgCallType.CONFIRM,
                exception.getHttpStatus(),
                exception.getResponseBody(),
                recordedAt);
    }

    public static Optional<PgPaymentRecord> createIfResponded(UUID id,
                                                              String paymentKey,
                                                              String orderId,
                                                              PaymentGatewayException exception,
                                                              LocalDateTime recordedAt)
    {
        if (!exception.hasResponse()) {
            return Optional.empty();
        }
        return Optional.of(create(id, paymentKey, orderId, exception, recordedAt));
    }
}
