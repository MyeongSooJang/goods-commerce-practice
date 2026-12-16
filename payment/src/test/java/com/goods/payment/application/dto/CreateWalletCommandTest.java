package com.goods.payment.application.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.payment.common.exception.CustomException;
import com.goods.payment.common.exception.ErrorCode;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CreateWalletCommandTest {

    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2024, 1, 1, 12, 0, 0);

    @Test
    void 회원_ID와_생성_시각이_있으면_만들어진다() {
        UUID memberId = UUID.randomUUID();

        CreateWalletCommand command = new CreateWalletCommand(memberId, CREATED_AT);

        assertThat(command.memberId()).isEqualTo(memberId);
        assertThat(command.createdAt()).isEqualTo(CREATED_AT);
    }

    @Test
    void 회원_ID가_없으면_만들_수_없다() {
        assertThatThrownBy(() -> new CreateWalletCommand(null, CREATED_AT))
                .isInstanceOf(CustomException.class)
                .hasMessage("회원 ID는 필수입니다.")
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_CHARGE_REQUEST);
    }

    @Test
    void 생성_시각이_없으면_만들_수_없다() {
        assertThatThrownBy(() -> new CreateWalletCommand(UUID.randomUUID(), null))
                .isInstanceOf(CustomException.class)
                .hasMessage("생성 시각은 필수입니다.")
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_CHARGE_REQUEST);
    }
}
