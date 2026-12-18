package com.goods.settlement.domain.entity;

import static com.goods.settlement.domain.entity.SettlementFixture.NOW;
import static com.goods.settlement.domain.entity.SettlementFixture.settlementItem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.settlement.common.exception.CustomException;
import com.goods.settlement.common.exception.ErrorCode;
import com.goods.settlement.domain.enumtype.SettlementItemStatus;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SettlementItemTest {

    private final UUID sellerId = UUID.randomUUID();

    @Test
    void 정산_항목을_만들면_수수료를_뺀_금액이_정해지고_정산_전_상태이다() {
        SettlementItem item = settlementItem(sellerId, 10_000);

        assertThat(item.getGrossAmount()).isEqualByComparingTo(BigDecimal.valueOf(10_000));
        assertThat(item.getFeeAmount()).isEqualByComparingTo(BigDecimal.valueOf(1_000));
        assertThat(item.getNetAmount()).isEqualByComparingTo(BigDecimal.valueOf(9_000));
        assertThat(item.getSettlementItemStatus()).isEqualTo(SettlementItemStatus.UNASSIGNED);
        assertThat(item.getSettlementId()).isNull();
    }

    @Test
    void 본인의_정산_전_항목은_정산을_요청할_수_있다() {
        SettlementItem item = settlementItem(sellerId, 10_000);

        assertThatCode(() -> item.validateRequestableBy(sellerId)).doesNotThrowAnyException();
    }

    @Test
    void 다른_판매자의_항목은_찾을_수_없는_항목으로_거절한다() {
        SettlementItem item = settlementItem(sellerId, 10_000);

        assertThatThrownBy(() -> item.validateRequestableBy(UUID.randomUUID()))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.SETTLEMENT_ITEM_NOT_FOUND);
    }

    @Test
    void 이미_정산에_연결된_항목은_정산을_요청할_수_없다() {
        SettlementItem item = settlementItem(sellerId, 10_000);
        item.assignSettlement(UUID.randomUUID());

        assertThatThrownBy(() -> item.validateRequestableBy(sellerId))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.SETTLEMENT_ITEM_NOT_REQUESTABLE);
    }

    @Test
    void 정산_대상_금액이_0이면_정산을_요청할_수_없다() {
        SettlementItem item = SettlementItem.create(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), sellerId, BigDecimal.ZERO, NOW, NOW);

        assertThatThrownBy(() -> item.validateRequestableBy(sellerId))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.SETTLEMENT_ITEM_NOT_REQUESTABLE);
    }

    @Test
    void 정산에_연결하면_정산_ID가_기록되고_연결된_상태가_된다() {
        SettlementItem item = settlementItem(sellerId, 10_000);
        UUID settlementId = UUID.randomUUID();

        item.assignSettlement(settlementId);

        assertThat(item.getSettlementId()).isEqualTo(settlementId);
        assertThat(item.getSettlementItemStatus()).isEqualTo(SettlementItemStatus.ASSIGNED);
    }

    @Test
    void 이미_연결된_항목은_다른_정산에_다시_연결할_수_없다() {
        SettlementItem item = settlementItem(sellerId, 10_000);
        item.assignSettlement(UUID.randomUUID());

        assertThatThrownBy(() -> item.assignSettlement(UUID.randomUUID()))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.SETTLEMENT_ITEM_NOT_REQUESTABLE);
    }
}
