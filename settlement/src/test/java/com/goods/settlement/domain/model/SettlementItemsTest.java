package com.goods.settlement.domain.model;

import static com.goods.settlement.domain.entity.SettlementFixture.settlementItem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.settlement.common.exception.CustomException;
import com.goods.settlement.common.exception.ErrorCode;
import com.goods.settlement.domain.entity.SettlementItem;
import com.goods.settlement.domain.enumtype.SettlementItemStatus;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SettlementItemsTest {

    private final UUID sellerId = UUID.randomUUID();

    @Test
    void 항목의_정산_대상_금액_수수료_정산_금액을_각각_합산한다() {
        SettlementItems items = new SettlementItems(List.of(
                settlementItem(sellerId, 10_000),
                settlementItem(sellerId, 20_000)));

        assertThat(items.sumGrossAmount()).isEqualByComparingTo(BigDecimal.valueOf(30_000));
        assertThat(items.sumFeeAmount()).isEqualByComparingTo(BigDecimal.valueOf(3_000));
        assertThat(items.sumNetAmount()).isEqualByComparingTo(BigDecimal.valueOf(27_000));
    }

    @Test
    void 항목이_없으면_정산을_요청할_수_없다() {
        SettlementItems items = new SettlementItems(List.of());

        assertThatThrownBy(() -> items.validateRequestableBy(sellerId))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.NO_SETTLEMENT_ITEM);
    }

    @Test
    void 항목_중_하나라도_요청할_수_없으면_정산을_요청할_수_없다() {
        SettlementItem assignedItem = settlementItem(sellerId, 20_000);
        assignedItem.assignSettlement(UUID.randomUUID());
        SettlementItems items = new SettlementItems(List.of(settlementItem(sellerId, 10_000), assignedItem));

        assertThatThrownBy(() -> items.validateRequestableBy(sellerId))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.SETTLEMENT_ITEM_NOT_REQUESTABLE);
    }

    @Test
    void 요청한_항목_ID가_조회된_항목에_없으면_찾을_수_없다() {
        SettlementItem item = settlementItem(sellerId, 10_000);
        SettlementItems items = new SettlementItems(List.of(item));

        assertThatThrownBy(() -> items.validateContainsAll(List.of(item.getSettlementItemId(), UUID.randomUUID())))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.SETTLEMENT_ITEM_NOT_FOUND);
    }

    @Test
    void 정산에_연결하면_모든_항목이_그_정산에_연결된다() {
        SettlementItems items = new SettlementItems(List.of(
                settlementItem(sellerId, 10_000),
                settlementItem(sellerId, 20_000)));
        UUID settlementId = UUID.randomUUID();

        items.assignTo(settlementId);

        assertThat(items.values())
                .allSatisfy(item -> {
                    assertThat(item.getSettlementId()).isEqualTo(settlementId);
                    assertThat(item.getSettlementItemStatus()).isEqualTo(SettlementItemStatus.ASSIGNED);
                });
    }
}
