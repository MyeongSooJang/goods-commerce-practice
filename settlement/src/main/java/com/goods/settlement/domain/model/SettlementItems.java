package com.goods.settlement.domain.model;

import com.goods.settlement.common.exception.CustomException;
import com.goods.settlement.common.exception.ErrorCode;
import com.goods.settlement.domain.entity.SettlementItem;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;

public class SettlementItems {

    private final List<SettlementItem> values;

    public SettlementItems(List<SettlementItem> values) {
        this.values = List.copyOf(Objects.requireNonNull(values));
    }

    public void validateContainsAll(List<UUID> settlementItemIds) {
        for (UUID settlementItemId : settlementItemIds) {
            boolean contained = values.stream().anyMatch(item -> item.isIdentifiedBy(settlementItemId));
            if (!contained) {
                throw new CustomException(
                        ErrorCode.SETTLEMENT_ITEM_NOT_FOUND,
                        "정산 항목을 찾을 수 없습니다. settlementItemId=" + settlementItemId
                );
            }
        }
    }

    public void validateRequestableBy(UUID sellerId) {
        if (values.isEmpty()) {
            throw new CustomException(ErrorCode.NO_SETTLEMENT_ITEM);
        }
        values.forEach(item -> item.validateRequestableBy(sellerId));
    }

    public BigDecimal sumGrossAmount() {
        return sum(SettlementItem::getGrossAmount);
    }

    public BigDecimal sumFeeAmount() {
        return sum(SettlementItem::getFeeAmount);
    }

    public BigDecimal sumNetAmount() {
        return sum(SettlementItem::getNetAmount);
    }

    public void assignTo(UUID settlementId) {
        values.forEach(item -> item.assignSettlement(settlementId));
    }

    public List<SettlementItem> values() {
        return values;
    }

    public int size() {
        return values.size();
    }

    private BigDecimal sum(Function<SettlementItem, BigDecimal> amountOf) {
        return values.stream().map(amountOf).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
