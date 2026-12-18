package com.goods.settlement.application.service;

import static com.goods.settlement.domain.entity.SettlementFixture.settlementItem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.goods.settlement.application.dto.SettlementRequestCommand;
import com.goods.settlement.application.dto.SettlementRequestResult;
import com.goods.settlement.application.service.fake.FakePaymentPort;
import com.goods.settlement.application.service.fake.InMemorySettlementItemRepository;
import com.goods.settlement.application.service.fake.InMemorySettlementRepository;
import com.goods.settlement.common.exception.CustomException;
import com.goods.settlement.common.exception.ErrorCode;
import com.goods.settlement.domain.entity.SettlementItem;
import com.goods.settlement.domain.enumtype.PayoutFailureReason;
import com.goods.settlement.domain.enumtype.SettlementItemStatus;
import com.goods.settlement.domain.enumtype.SettlementStatus;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class SettlementRequestServiceTest {

    private final InMemorySettlementRepository settlementRepository = new InMemorySettlementRepository();
    private final InMemorySettlementItemRepository settlementItemRepository = new InMemorySettlementItemRepository();
    private final FakePaymentPort paymentPort = new FakePaymentPort();
    private final TransactionTemplate transactionTemplate =
            new TransactionTemplate(mock(PlatformTransactionManager.class));

    private final SettlementRequestService settlementRequestService = new SettlementRequestService(
            settlementRepository,
            settlementItemRepository,
            new SettlementPayoutService(settlementRepository, paymentPort, transactionTemplate),
            transactionTemplate);

    private final UUID sellerId = UUID.randomUUID();

    @Test
    void 선택한_항목을_정산_요청하면_항목이_정산에_연결되고_지급이_끝나면_완료된다() {
        SettlementItem first = savedItem(sellerId, 10_000);
        SettlementItem second = savedItem(sellerId, 20_000);
        savedItem(sellerId, 40_000);

        SettlementRequestResult result = settlementRequestService.requestSettlement(
                new SettlementRequestCommand(sellerId, List.of(first.getSettlementItemId(), second.getSettlementItemId())));

        assertThat(result.settlement().getSettlementStatus()).isEqualTo(SettlementStatus.COMPLETED);
        assertThat(result.settlement().getFinalSettlementAmount()).isEqualByComparingTo(BigDecimal.valueOf(27_000));
        assertThat(result.settlementItemCount()).isEqualTo(2);
        assertThat(first.getSettlementId()).isEqualTo(result.settlement().getSettlementId());
        assertThat(paymentPort.depositedSettlementIds()).containsExactly(result.settlement().getSettlementId());
    }

    @Test
    void 지급에_실패하면_정산은_실패_상태와_사유를_갖고_항목은_연결된_채로_남는다() {
        SettlementItem item = savedItem(sellerId, 10_000);
        paymentPort.failWith(PayoutFailureReason.INTERNAL_ERROR);

        SettlementRequestResult result = settlementRequestService.requestSettlement(
                new SettlementRequestCommand(sellerId, List.of(item.getSettlementItemId())));

        assertThat(result.settlement().getSettlementStatus()).isEqualTo(SettlementStatus.FAILED);
        assertThat(result.settlement().getLastFailureReason()).isEqualTo("INTERNAL_ERROR");
        assertThat(item.getSettlementItemStatus()).isEqualTo(SettlementItemStatus.ASSIGNED);
    }

    @Test
    void 이미_정산된_항목을_다시_요청하면_거절하고_지급하지_않는다() {
        SettlementItem item = savedItem(sellerId, 10_000);
        SettlementRequestCommand command = new SettlementRequestCommand(sellerId, List.of(item.getSettlementItemId()));
        settlementRequestService.requestSettlement(command);

        assertThatThrownBy(() -> settlementRequestService.requestSettlement(command))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.SETTLEMENT_ITEM_NOT_REQUESTABLE);
        assertThat(paymentPort.depositedSettlementIds()).hasSize(1);
    }

    @Test
    void 다른_판매자의_항목을_정산_요청하면_찾을_수_없다() {
        SettlementItem otherSellersItem = savedItem(UUID.randomUUID(), 10_000);

        assertThatThrownBy(() -> settlementRequestService.requestSettlement(
                new SettlementRequestCommand(sellerId, List.of(otherSellersItem.getSettlementItemId()))))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.SETTLEMENT_ITEM_NOT_FOUND);
        assertThat(paymentPort.depositedSettlementIds()).isEmpty();
    }

    @Test
    void 전체_정산_요청은_정산_가능한_항목을_모두_하나의_정산으로_묶는다() {
        SettlementItem first = savedItem(sellerId, 10_000);
        SettlementItem second = savedItem(sellerId, 20_000);
        SettlementItem assigned = savedItem(sellerId, 40_000);
        assigned.assignSettlement(UUID.randomUUID());
        savedItem(UUID.randomUUID(), 50_000);

        SettlementRequestResult result = settlementRequestService.requestAllSettlement(sellerId);

        assertThat(result.settlementItemCount()).isEqualTo(2);
        assertThat(result.settlement().getTotalSalesAmount()).isEqualByComparingTo(BigDecimal.valueOf(30_000));
        assertThat(first.getSettlementId()).isEqualTo(result.settlement().getSettlementId());
        assertThat(second.getSettlementId()).isEqualTo(result.settlement().getSettlementId());
    }

    @Test
    void 정산_가능한_항목이_없으면_전체_정산을_요청할_수_없다() {
        assertThatThrownBy(() -> settlementRequestService.requestAllSettlement(sellerId))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.NO_SETTLEMENT_ITEM);
        assertThat(paymentPort.depositedSettlementIds()).isEmpty();
    }

    private SettlementItem savedItem(UUID itemSellerId, long grossAmount) {
        return settlementItemRepository.save(settlementItem(itemSellerId, grossAmount));
    }
}
