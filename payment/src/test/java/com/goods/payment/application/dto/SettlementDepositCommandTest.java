package com.goods.payment.application.dto;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.payment.common.exception.ErrorCode;
import com.goods.payment.common.exception.InvalidSettlementPayoutRequestException;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SettlementDepositCommandTest {

    @Test
    void 정산_ID가_없으면_만들_수_없다() {
        assertThatThrownBy(() -> new SettlementDepositCommand(null, UUID.randomUUID(), 5_000L))
                .isInstanceOf(InvalidSettlementPayoutRequestException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_SETTLEMENT_PAYOUT_REQUEST);
    }

    @Test
    void 판매자_회원_ID가_없으면_만들_수_없다() {
        assertThatThrownBy(() -> new SettlementDepositCommand(UUID.randomUUID(), null, 5_000L))
                .isInstanceOf(InvalidSettlementPayoutRequestException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_SETTLEMENT_PAYOUT_REQUEST);
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L})
    void 지급_금액이_0_이하면_만들_수_없다(long payoutAmount) {
        assertThatThrownBy(() -> new SettlementDepositCommand(UUID.randomUUID(), UUID.randomUUID(), payoutAmount))
                .isInstanceOf(InvalidSettlementPayoutRequestException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_SETTLEMENT_PAYOUT_REQUEST);
    }
}
