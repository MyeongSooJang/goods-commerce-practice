package com.goods.settlement.presentation.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

import com.goods.common.security.auth.dto.AuthenticatedMember;
import com.goods.common.security.auth.enumtype.MemberRole;
import com.goods.settlement.application.service.SettlementPayoutService;
import com.goods.settlement.common.exception.CustomException;
import com.goods.settlement.common.exception.ErrorCode;
import com.goods.settlement.presentation.dto.request.ManualFailedPayoutRequest;
import com.goods.settlement.presentation.dto.response.ApiResponse;
import com.goods.settlement.presentation.dto.response.ManualFailedPayoutResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

@ExtendWith(MockitoExtension.class)
class SettlementOpsControllerTest {

    private static final AuthenticatedMember ADMIN =
            new AuthenticatedMember(UUID.randomUUID(), MemberRole.ADMIN, UUID.randomUUID());

    @Mock
    private SettlementPayoutService settlementPayoutService;

    @InjectMocks
    private SettlementOpsController settlementOpsController;

    @Test
    void 수동_재지급_요청이_유효하면_200을_반환하고_재지급을_시작한다() {
        UUID settlementId = UUID.randomUUID();

        ResponseEntity<ApiResponse<?>> response = settlementOpsController.requestManualFailedPayout(
                ADMIN,
                new ManualFailedPayoutRequest(settlementId.toString())
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().success()).isTrue();
        assertThat(response.getBody().data()).isInstanceOf(ManualFailedPayoutResponse.class);
        verify(settlementPayoutService).retryManually(settlementId);
    }

    @Test
    void 정산_ID_형식이_잘못되면_400을_반환한다() {
        ResponseEntity<ApiResponse<?>> response = settlementOpsController.requestManualFailedPayout(
                ADMIN,
                new ManualFailedPayoutRequest("invalid-uuid")
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().success()).isFalse();
        assertThat(response.getBody().error().code()).isEqualTo("INVALID_INPUT_VALUE");
    }

    @Test
    void 수동_재지급이_정책상_불가하면_그_예외가_그대로_전달된다() {
        UUID settlementId = UUID.randomUUID();
        doThrow(new CustomException(ErrorCode.MANUAL_RETRY_NOT_ALLOWED))
                .when(settlementPayoutService).retryManually(settlementId);

        assertThatThrownBy(() -> settlementOpsController.requestManualFailedPayout(
                ADMIN,
                new ManualFailedPayoutRequest(settlementId.toString())))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.MANUAL_RETRY_NOT_ALLOWED);
    }
}
