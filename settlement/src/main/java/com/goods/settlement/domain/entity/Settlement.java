package com.goods.settlement.domain.entity;

import com.goods.settlement.common.exception.CustomException;
import com.goods.settlement.common.exception.ErrorCode;
import com.goods.settlement.domain.enumtype.PayoutFailureReason;
import com.goods.settlement.domain.enumtype.SettlementStatus;
import com.goods.settlement.domain.model.Money;
import com.goods.settlement.domain.model.MoneyConverter;
import com.goods.settlement.domain.model.SettlementItems;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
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

@Getter
@Entity
@Table(name = "settlement")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Settlement {

    @Id
    @Column(name = "settlement_id", updatable = false)
    private UUID settlementId;

    @Column(name = "seller_id", nullable = false)
    private UUID sellerId;

    @Column(name = "settlement_year", nullable = false)
    private Integer settlementYear;

    @Column(name = "settlement_month", nullable = false)
    private Integer settlementMonth;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "total_sales_amount", nullable = false)
    private Money totalSalesAmount;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "fee_amount", nullable = false)
    private Money feeAmount;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "final_settlement_amount", nullable = false)
    private Money finalSettlementAmount;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "settled_amount", nullable = false)
    private Money settledAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "settlement_status", nullable = false)
    private SettlementStatus settlementStatus;

    @Column(name = "settled_at")
    private LocalDateTime settledAt;

    @Column(name = "last_failure_reason")
    private String lastFailureReason;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private LocalDateTime requestedAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    private Settlement(
            UUID settlementId,
            UUID sellerId,
            SettlementItems items,
            LocalDateTime requestedAt
    ) {
        this.settlementId = Objects.requireNonNull(settlementId);
        this.sellerId = Objects.requireNonNull(sellerId);
        this.settlementYear = requestedAt.getYear();
        this.settlementMonth = requestedAt.getMonthValue();
        this.totalSalesAmount = items.sumGrossAmount();
        this.feeAmount = items.sumFeeAmount();
        this.finalSettlementAmount = items.sumNetAmount();
        this.settledAmount = Money.ZERO;
        this.settlementStatus = SettlementStatus.PROCESSING;
        this.requestedAt = requestedAt;
        this.updatedAt = requestedAt;
    }

    public static Settlement create(
            UUID settlementId,
            UUID sellerId,
            SettlementItems items,
            LocalDateTime requestedAt
    ) {
        Objects.requireNonNull(requestedAt);
        items.validateRequestableBy(sellerId);
        return new Settlement(settlementId, sellerId, items, requestedAt);
    }

    public void complete(LocalDateTime now) {
        if (settlementStatus == SettlementStatus.COMPLETED) {
            return;
        }
        this.settledAmount = finalSettlementAmount;
        this.settledAt = Objects.requireNonNull(now);
        this.updatedAt = now;
        this.lastFailureReason = null;
        this.settlementStatus = SettlementStatus.COMPLETED;
    }

    public void fail(PayoutFailureReason reason, LocalDateTime now) {
        if (settlementStatus == SettlementStatus.COMPLETED) {
            return;
        }
        this.lastFailureReason = Objects.requireNonNull(reason).name();
        this.updatedAt = Objects.requireNonNull(now);
        this.settlementStatus = SettlementStatus.FAILED;
    }

    public boolean isAutoRetryable() {
        return settlementStatus == SettlementStatus.FAILED
                && findFailureReason().map(PayoutFailureReason::isRetryable).orElse(false);
    }

    public boolean isManualRetryable() {
        return settlementStatus == SettlementStatus.FAILED && !isAutoRetryable();
    }

    public void retryAutomatically(LocalDateTime now) {
        if (!isAutoRetryable()) {
            throw new CustomException(
                    ErrorCode.INVALID_SETTLEMENT_STATE,
                    "자동 재지급할 수 없는 정산입니다. settlementId=" + settlementId
            );
        }
        restartPayout(now);
    }

    public void retryManually(LocalDateTime now) {
        if (!isManualRetryable()) {
            throw new CustomException(
                    ErrorCode.MANUAL_RETRY_NOT_ALLOWED,
                    "수동 재지급할 수 없는 정산입니다. settlementId=" + settlementId
            );
        }
        restartPayout(now);
    }

    private void restartPayout(LocalDateTime now) {
        this.lastFailureReason = null;
        this.updatedAt = Objects.requireNonNull(now);
        this.settlementStatus = SettlementStatus.PROCESSING;
    }

    private Optional<PayoutFailureReason> findFailureReason() {
        return PayoutFailureReason.find(lastFailureReason);
    }
}
