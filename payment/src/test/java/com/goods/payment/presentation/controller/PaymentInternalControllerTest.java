package com.goods.payment.presentation.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.goods.payment.application.dto.SettlementDepositCommand;
import com.goods.payment.application.service.PaymentSearchService;
import com.goods.payment.application.service.SettlementPayoutService;
import com.goods.payment.presentation.dto.response.ApiResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class PaymentInternalControllerTest {

    private final PaymentSearchService paymentSearchService = mock(PaymentSearchService.class);
    private final SettlementPayoutService settlementPayoutService = mock(SettlementPayoutService.class);
    private final PaymentInternalController controller =
            new PaymentInternalController(paymentSearchService, settlementPayoutService);

    @Test
    void 정산금_입금_요청이_성공하면_200과_성공_응답을_반환한다() {
        SettlementDepositCommand command = new SettlementDepositCommand(UUID.randomUUID(), UUID.randomUUID(), 5_000L);

        ResponseEntity<ApiResponse<Void>> response = controller.depositSettlementPayout(command);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().success()).isTrue();
        verify(settlementPayoutService).deposit(command);
    }
}
