package com.goods.settlement.application.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SettlementRequestCommandTest {

    @Test
    void 중복된_항목_ID는_하나로_합치고_순서를_유지한다() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();

        SettlementRequestCommand command = new SettlementRequestCommand(
                UUID.randomUUID(), List.of(first, second, first));

        assertThat(command.settlementItemIds()).containsExactly(first, second);
    }

    @Test
    void 판매자_ID가_없으면_만들_수_없다() {
        assertThatThrownBy(() -> new SettlementRequestCommand(null, List.of(UUID.randomUUID())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("sellerId must not be null.");
    }

    @Test
    void 항목_ID_목록이_비어_있으면_만들_수_없다() {
        assertThatThrownBy(() -> new SettlementRequestCommand(UUID.randomUUID(), new ArrayList<>()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("settlementItemIds must not be empty.");
    }

    @Test
    void 항목_ID_목록에_null이_있으면_만들_수_없다() {
        assertThatThrownBy(() -> new SettlementRequestCommand(
                UUID.randomUUID(), Arrays.asList(UUID.randomUUID(), null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("settlementItemId must not be null.");
    }
}
