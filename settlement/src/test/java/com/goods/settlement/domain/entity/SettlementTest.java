package com.goods.settlement.domain.entity;

import static com.goods.settlement.domain.entity.SettlementFixture.NOW;
import static com.goods.settlement.domain.entity.SettlementFixture.processingSettlement;
import static com.goods.settlement.domain.entity.SettlementFixture.settlementItem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.settlement.common.exception.CustomException;
import com.goods.settlement.common.exception.ErrorCode;
import com.goods.settlement.domain.enumtype.PayoutFailureReason;
import com.goods.settlement.domain.enumtype.SettlementStatus;
import com.goods.settlement.domain.model.SettlementItems;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SettlementTest {

    private final UUID sellerId = UUID.randomUUID();

    @Test
    void 정산을_만들면_항목_합계로_금액이_정해지고_처리_중_상태로_시작한다() {
        SettlementItems items = new SettlementItems(List.of(
                settlementItem(sellerId, 10_000),
                settlementItem(sellerId, 20_000)));

        Settlement settlement = Settlement.create(UUID.randomUUID(), sellerId, items, NOW);

        assertThat(settlement.getTotalSalesAmount()).isEqualByComparingTo(BigDecimal.valueOf(30_000));
        assertThat(settlement.getFeeAmount()).isEqualByComparingTo(BigDecimal.valueOf(3_000));
        assertThat(settlement.getFinalSettlementAmount()).isEqualByComparingTo(BigDecimal.valueOf(27_000));
        assertThat(settlement.getSettledAmount()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(settlement.getSettlementStatus()).isEqualTo(SettlementStatus.PROCESSING);
        assertThat(settlement.getSettlementYear()).isEqualTo(2026);
        assertThat(settlement.getSettlementMonth()).isEqualTo(3);
    }

    @Test
    void 다른_판매자의_항목으로는_정산을_만들_수_없다() {
        SettlementItems items = new SettlementItems(List.of(settlementItem(UUID.randomUUID(), 10_000)));

        assertThatThrownBy(() -> Settlement.create(UUID.randomUUID(), sellerId, items, NOW))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.SETTLEMENT_ITEM_NOT_FOUND);
    }

    @Test
    void 지급이_끝나면_정산_금액이_지급된_금액으로_기록되고_완료_상태가_된다() {
        Settlement settlement = processingSettlement(sellerId, 10_000);

        settlement.complete(NOW.plusMinutes(1));

        assertThat(settlement.getSettlementStatus()).isEqualTo(SettlementStatus.COMPLETED);
        assertThat(settlement.getSettledAmount()).isEqualByComparingTo(BigDecimal.valueOf(9_000));
        assertThat(settlement.getSettledAt()).isEqualTo(NOW.plusMinutes(1));
    }

    @Test
    void 이미_완료된_정산을_다시_완료해도_처음_지급_시각이_유지된다() {
        Settlement settlement = processingSettlement(sellerId, 10_000);
        settlement.complete(NOW.plusMinutes(1));

        settlement.complete(NOW.plusMinutes(9));

        assertThat(settlement.getSettledAt()).isEqualTo(NOW.plusMinutes(1));
    }

    @Test
    void 지급에_실패하면_실패_상태와_사유가_기록된다() {
        Settlement settlement = processingSettlement(sellerId, 10_000);

        settlement.fail(PayoutFailureReason.INTERNAL_ERROR, NOW.plusMinutes(1));

        assertThat(settlement.getSettlementStatus()).isEqualTo(SettlementStatus.FAILED);
        assertThat(settlement.getLastFailureReason()).isEqualTo("INTERNAL_ERROR");
    }

    @Test
    void 이미_완료된_정산은_실패로_바뀌지_않는다() {
        Settlement settlement = processingSettlement(sellerId, 10_000);
        settlement.complete(NOW.plusMinutes(1));

        settlement.fail(PayoutFailureReason.INTERNAL_ERROR, NOW.plusMinutes(2));

        assertThat(settlement.getSettlementStatus()).isEqualTo(SettlementStatus.COMPLETED);
        assertThat(settlement.getLastFailureReason()).isNull();
    }

    @Test
    void 재시도할_수_있는_사유로_실패한_정산은_자동_재시도로_처리_중이_된다() {
        Settlement settlement = processingSettlement(sellerId, 10_000);
        settlement.fail(PayoutFailureReason.INTERNAL_ERROR, NOW.plusMinutes(1));

        assertThat(settlement.isAutoRetryable()).isTrue();
        settlement.retryAutomatically(NOW.plusMinutes(10));

        assertThat(settlement.getSettlementStatus()).isEqualTo(SettlementStatus.PROCESSING);
        assertThat(settlement.getLastFailureReason()).isNull();
    }

    @Test
    void 재시도할_수_없는_사유로_실패한_정산은_자동_재시도할_수_없다() {
        Settlement settlement = processingSettlement(sellerId, 10_000);
        settlement.fail(PayoutFailureReason.INVALID_PAYOUT_AMOUNT, NOW.plusMinutes(1));

        assertThat(settlement.isAutoRetryable()).isFalse();
        assertThatThrownBy(() -> settlement.retryAutomatically(NOW.plusMinutes(10)))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_SETTLEMENT_STATE);
    }

    @Test
    void 재시도할_수_없는_사유로_실패한_정산은_수동_재지급으로_처리_중이_된다() {
        Settlement settlement = processingSettlement(sellerId, 10_000);
        settlement.fail(PayoutFailureReason.INVALID_PAYOUT_AMOUNT, NOW.plusMinutes(1));

        assertThat(settlement.isManualRetryable()).isTrue();
        settlement.retryManually(NOW.plusMinutes(10));

        assertThat(settlement.getSettlementStatus()).isEqualTo(SettlementStatus.PROCESSING);
    }

    @Test
    void 자동_재시도_대상인_정산은_수동_재지급할_수_없다() {
        Settlement settlement = processingSettlement(sellerId, 10_000);
        settlement.fail(PayoutFailureReason.INTERNAL_ERROR, NOW.plusMinutes(1));

        assertThatThrownBy(() -> settlement.retryManually(NOW.plusMinutes(10)))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.MANUAL_RETRY_NOT_ALLOWED);
    }

    @Test
    void 알_수_없는_실패_사유의_정산은_수동_재지급할_수_있다() {
        Settlement settlement = processingSettlement(sellerId, 10_000);
        settlement.fail(PayoutFailureReason.INTERNAL_ERROR, NOW.plusMinutes(1));
        org.springframework.test.util.ReflectionTestUtils.setField(settlement, "lastFailureReason", "LEGACY_UNKNOWN");

        assertThat(settlement.isAutoRetryable()).isFalse();
        assertThat(settlement.isManualRetryable()).isTrue();
    }

    @Test
    void 실패하지_않은_정산은_재지급할_수_없다() {
        Settlement settlement = processingSettlement(sellerId, 10_000);

        assertThatThrownBy(() -> settlement.retryManually(NOW.plusMinutes(10)))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.MANUAL_RETRY_NOT_ALLOWED);
    }
}
