package com.goods.payment.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("CardFailureReason 테스트")
class CardFailureReasonTest {

    @Test
    @DisplayName("사유가 있으면 그대로 쓴다")
    void value_withReason_keepsReason() {
        assertThat(new CardFailureReason("한도 초과").value()).isEqualTo("한도 초과");
    }

    @Test
    @DisplayName("사유가 null이거나 비어 있으면 기본 사유를 쓴다")
    void value_nullOrBlank_usesDefaultReason() {
        String defaultReason = "카드 결제 승인 처리에 실패했습니다.";

        assertThat(new CardFailureReason(null).value()).isEqualTo(defaultReason);
        assertThat(new CardFailureReason("  ").value()).isEqualTo(defaultReason);
    }
}
