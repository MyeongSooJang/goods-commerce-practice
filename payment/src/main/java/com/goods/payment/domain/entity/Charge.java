package com.goods.payment.domain.entity;

import com.goods.payment.common.exception.InvalidChargeRequestException;
import com.goods.payment.domain.enumtype.ChargeStatus;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.model.MoneyConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Optional;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
//변경감지
@Getter
@Entity
@Table(name = "charge", schema = "payment")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
/**
 * 충전 요청과 확인 결과를 표현하는 charge aggregate다.
 * 요청 생성 이후 PENDING, SUCCESS, FAILED, CANCELLED 상태 전이를 스스로 보장한다.
 */
public class Charge extends AssignedIdEntity {

    private static final String DEFAULT_FAILURE_REASON = "Payment confirmation failed.";

    @Id
    @Column(name = "charge_id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "member_id", nullable = false)
    private UUID memberId;

    @Column(name = "wallet_id")
    private UUID walletId;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "requested_amount", nullable = false)
    private Money requestedAmount;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "approved_amount")
    private Money approvedAmount;

    @Column(name = "toss_bank_code", length = 30)
    private String tossBankCode;

    @Column(name = "pg_order_id", nullable = false, unique = true, length = 100)
    private String pgOrderId;

    @Column(name = "pg_payment_key", length = 200)
    private String pgPaymentKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "charge_status", nullable = false)
    private ChargeStatus chargeStatus;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private LocalDateTime requestedAt;

    @Column(name = "approved_at")
    private LocalDateTime approvedAt;

    @Column(name = "failed_at")
    private LocalDateTime failedAt;

    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    /**
     * 전체 필드 생성자 (테스트나 필수 상황에서 사용)
     */
    private Charge(
            UUID id,
            UUID memberId,
            UUID walletId,
            Money requestedAmount,
            Money approvedAmount,
            String tossBankCode,
            String pgOrderId,
            String pgPaymentKey,
            ChargeStatus chargeStatus,
            LocalDateTime requestedAt,
            LocalDateTime approvedAt,
            LocalDateTime failedAt,
            String failureReason
    ) {
        this.id = Objects.requireNonNull(id);
        this.memberId = Objects.requireNonNull(memberId);
        this.walletId = walletId;
        this.requestedAmount = Objects.requireNonNull(requestedAmount);
        this.approvedAmount = approvedAmount;
        this.tossBankCode = tossBankCode;
        this.pgOrderId = Objects.requireNonNull(pgOrderId);
        this.pgPaymentKey = pgPaymentKey;
        this.chargeStatus = Objects.requireNonNull(chargeStatus);
        this.requestedAt = Objects.requireNonNull(requestedAt);
        this.approvedAt = approvedAt;
        this.failedAt = failedAt;
        this.failureReason = failureReason;
    }

    public static Charge create(
            UUID id,
            UUID memberId,
            UUID walletId,
            Money requestedAmount,
            String pgOrderId,
            LocalDateTime requestedAt
    ) {
        if (!requestedAmount.isPositive()) {
            throw new InvalidChargeRequestException("금액은 0보다 커야 합니다.");
        }
        return new Charge(
                id,
                memberId,
                walletId,
                requestedAmount,
                null,
                null,
                pgOrderId,
                null,
                ChargeStatus.PENDING,
                requestedAt,
                null,
                null,
                null
        );
    }

    /**
     * PG 승인을 요청하기 전에 대기 상태이고 PG 주문 ID와 금액이 충전 요청과 일치하는지 검증한다.
     */
    public void validateConfirmable(String pgOrderId, Money amount) {
        validatePendingStatus();
        if (!Objects.equals(this.pgOrderId, pgOrderId)) {
            throw new InvalidChargeRequestException("PG 주문 ID가 충전 요청 정보와 일치하지 않습니다.");
        }
        if (!requestedAmount.equals(amount)) {
            throw new InvalidChargeRequestException("승인 금액이 충전 요청 금액과 일치하지 않습니다.");
        }
    }

    public void requestConfirmation(String pgOrderId,
                                    Money amount,
                                    String pgPaymentKey)
    {
        validateConfirmable(pgOrderId, amount);
        if (this.pgPaymentKey != null && !this.pgPaymentKey.equals(pgPaymentKey)) {
            throw new InvalidChargeRequestException("다른 결제 키로 승인을 요청한 충전입니다.");
        }
        this.pgPaymentKey = Objects.requireNonNull(pgPaymentKey);
    }

    public boolean isAwaitingConfirmationResult() {
        return isPending() && pgPaymentKey != null;
    }

    /**
     * PG 확인 완료 정보를 반영하고 charge를 SUCCESS 상태로 이행한다.
     */
    public void approve(Money approvedAmount, String pgPaymentKey, LocalDateTime approvedAt, String tossBankCode) {
        validatePendingStatus();
        this.approvedAmount = Objects.requireNonNull(approvedAmount);
        this.pgPaymentKey = Objects.requireNonNull(pgPaymentKey);
        this.approvedAt = Objects.requireNonNull(approvedAt);
        this.tossBankCode = tossBankCode;
        this.failedAt = null;
        this.failureReason = null;
        this.chargeStatus = ChargeStatus.CONFIRM_SUCCESS;
    }

    // 충전 실패 리다이렉트 이유를 기록하고 charge를 REDIRECT_FAILED 상태로 이행한다.
    public void failAtRedirect(String failureCode, String failureMessage, LocalDateTime failedAt) {
        validatePendingStatus();
        if (isAwaitingConfirmationResult()) {
            throw new InvalidChargeRequestException("승인 결과를 확인 중인 충전은 실패 처리할 수 없습니다.");
        }
        this.failedAt = Objects.requireNonNull(failedAt);
        this.failureReason = formatRedirectFailureReason(failureCode, failureMessage);
        this.chargeStatus = ChargeStatus.REDIRECT_FAILED;
    }

    /**
     * 충전 확인 실패 이유를 기록하고 charge를 FAILED 상태로 이행한다.
     */
    public void fail(String failureReason, LocalDateTime failedAt) {
        validatePendingStatus();
        this.failedAt = Objects.requireNonNull(failedAt);
        this.failureReason = failureReason == null || failureReason.isBlank() ? DEFAULT_FAILURE_REASON : failureReason;
        this.chargeStatus = ChargeStatus.CONFIRM_FAILED;
    }

    /**
     * 아직 확인하지 않은 charge를 취소 상태로 이행한다.
     */
    public void cancel() {
        validatePendingStatus();
        this.chargeStatus = ChargeStatus.CANCELLED;
    }

    public Optional<Money> findApprovedAmount() {
        return Optional.ofNullable(approvedAmount);
    }

    // 현재 충전 상태가 대기중인지 확인한다.
    public boolean isPending() {
        return chargeStatus == ChargeStatus.PENDING;
    }


    // 현재 충전 상태가 리다이렉트 실패인지 확인한다.
    public boolean isRedirectFailed() {
        return chargeStatus == ChargeStatus.REDIRECT_FAILED;
    }


    // 충전 상태가 확인 완료거나 리다이렉트 실패인지 확인한다.
    // 현재 충전 상태가 확인 완료인지 확인한다.
    public boolean isSuccess() {
        return chargeStatus == ChargeStatus.CONFIRM_SUCCESS;
    }

    private String formatRedirectFailureReason(String failureCode, String failureMessage) {
        if (failureCode == null || failureCode.isBlank()) {
            return Objects.requireNonNull(failureMessage);
        }
        return "[%s] %s".formatted(failureCode, failureMessage);
    }

    /**
     * charge 상태 변경은 PENDING에서만 허용된다.
     * <p>
     * 도메인 규칙은 엔티티 내부에서
     * 서비스 계층이 만들 수 없는 상태 이행만을 방지한다.
     */
    private void validatePendingStatus() {
        if (!isPending()) {
            throw new IllegalStateException("대기 상태의 충전만 변경할 수 있습니다.");
        }
    }

}
