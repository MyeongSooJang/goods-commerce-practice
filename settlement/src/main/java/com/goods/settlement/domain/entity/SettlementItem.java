package com.goods.settlement.domain.entity;

import com.goods.settlement.common.exception.CustomException;
import com.goods.settlement.common.exception.ErrorCode;
import com.goods.settlement.domain.enumtype.SettlementItemStatus;
import com.goods.settlement.domain.model.Money;
import com.goods.settlement.domain.model.MoneyConverter;
import com.goods.settlement.domain.model.SettlementFeePolicy;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "settlement_item")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SettlementItem {

    @Id
    @Column(name = "settlement_item_id", updatable = false)
    private UUID settlementItemId;

    @Column(name = "settlement_id")
    private UUID settlementId;

    @Enumerated(EnumType.STRING)
    @Column(name = "settlement_item_status", nullable = false)
    private SettlementItemStatus settlementItemStatus;

    @Column(name = "order_id", nullable = false)
    private UUID orderId;

    @Column(name = "escrow_id", nullable = false, unique = true)
    private UUID escrowId;

    @Column(name = "seller_id", nullable = false)
    private UUID sellerId;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "gross_amount", nullable = false)
    private Money grossAmount;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "fee_amount", nullable = false)
    private Money feeAmount;

    @Convert(converter = MoneyConverter.class)
    @Column(name = "net_amount", nullable = false)
    private Money netAmount;

    @Column(name = "released_at", nullable = false)
    private LocalDateTime releasedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private SettlementItem(
            UUID settlementItemId,
            UUID orderId,
            UUID escrowId,
            UUID sellerId,
            Money grossAmount,
            Money feeAmount,
            Money netAmount,
            LocalDateTime releasedAt,
            LocalDateTime createdAt
    ) {
        this.settlementItemId = Objects.requireNonNull(settlementItemId);
        this.settlementItemStatus = SettlementItemStatus.UNASSIGNED;
        this.orderId = Objects.requireNonNull(orderId);
        this.escrowId = Objects.requireNonNull(escrowId);
        this.sellerId = Objects.requireNonNull(sellerId);
        this.grossAmount = Objects.requireNonNull(grossAmount);
        this.feeAmount = Objects.requireNonNull(feeAmount);
        this.netAmount = Objects.requireNonNull(netAmount);
        this.releasedAt = Objects.requireNonNull(releasedAt);
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    public static SettlementItem create(
            UUID settlementItemId,
            UUID orderId,
            UUID escrowId,
            UUID sellerId,
            Money grossAmount,
            LocalDateTime releasedAt,
            LocalDateTime createdAt
    ) {
        Money feeAmount = SettlementFeePolicy.calculateFee(grossAmount);
        return new SettlementItem(
                settlementItemId,
                orderId,
                escrowId,
                sellerId,
                grossAmount,
                feeAmount,
                grossAmount.minus(feeAmount),
                releasedAt,
                createdAt
        );
    }

    public boolean isIdentifiedBy(UUID settlementItemId) {
        return this.settlementItemId.equals(settlementItemId);
    }

    public void validateRequestableBy(UUID sellerId) {
        if (!this.sellerId.equals(sellerId)) {
            throw new CustomException(
                    ErrorCode.SETTLEMENT_ITEM_NOT_FOUND,
                    "정산 항목을 찾을 수 없습니다. settlementItemId=" + settlementItemId
            );
        }
        if (settlementItemStatus == SettlementItemStatus.ASSIGNED) {
            throw new CustomException(
                    ErrorCode.SETTLEMENT_ITEM_NOT_REQUESTABLE,
                    "이미 정산된 항목입니다. settlementItemId=" + settlementItemId
            );
        }
        if (!grossAmount.isPositive()) {
            throw new CustomException(
                    ErrorCode.SETTLEMENT_ITEM_NOT_REQUESTABLE,
                    "정산 금액이 0보다 커야 합니다. settlementItemId=" + settlementItemId
            );
        }
    }

    public void assignSettlement(UUID settlementId) {
        if (settlementItemStatus == SettlementItemStatus.ASSIGNED) {
            throw new CustomException(
                    ErrorCode.SETTLEMENT_ITEM_NOT_REQUESTABLE,
                    "이미 정산된 항목입니다. settlementItemId=" + settlementItemId
            );
        }
        this.settlementId = Objects.requireNonNull(settlementId);
        this.settlementItemStatus = SettlementItemStatus.ASSIGNED;
    }
}
