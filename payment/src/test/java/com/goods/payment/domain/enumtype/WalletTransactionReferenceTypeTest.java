package com.goods.payment.domain.enumtype;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class WalletTransactionReferenceTypeTest {

    @Test
    void 정산_유형은_새_유형과_옛_월_정산_부분_정산_유형을_모두_포함한다() {
        assertThat(WalletTransactionReferenceType.settlementTypes()).containsExactlyInAnyOrder(
                WalletTransactionReferenceType.SETTLEMENT,
                WalletTransactionReferenceType.MONTHLY_SETTLEMENT,
                WalletTransactionReferenceType.PARTIAL_SETTLEMENT);
    }
}
