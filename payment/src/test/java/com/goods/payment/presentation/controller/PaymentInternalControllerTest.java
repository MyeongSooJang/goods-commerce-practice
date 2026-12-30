package com.goods.payment.presentation.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.goods.payment.application.dto.OrderPaymentApiCommand;
import com.goods.payment.application.dto.OrderPaymentApiLineCommand;
import com.goods.payment.application.dto.OrderPaymentApiResult;
import com.goods.payment.application.dto.SettlementDepositCommand;
import com.goods.payment.application.service.OrderPaymentService;
import com.goods.payment.application.service.PaymentRefundService;
import com.goods.payment.application.service.PaymentSearchService;
import com.goods.payment.application.service.SettlementPayoutService;
import com.goods.payment.presentation.dto.response.ApiResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class PaymentInternalControllerTest {

    private final PaymentSearchService paymentSearchService = mock(PaymentSearchService.class);
    private final SettlementPayoutService settlementPayoutService = mock(SettlementPayoutService.class);
    private final OrderPaymentService orderPaymentService = mock(OrderPaymentService.class);
    private final PaymentInternalController controller =
            new PaymentInternalController(
                    paymentSearchService,
                    settlementPayoutService,
                    orderPaymentService,
                    mock(PaymentRefundService.class)
            );

    @Test
    void 정산금_입금_요청이_성공하면_200과_성공_응답을_반환한다() {
        SettlementDepositCommand command = new SettlementDepositCommand(UUID.randomUUID(), UUID.randomUUID(), 5_000L);

        ResponseEntity<ApiResponse<Void>> response = controller.depositSettlementPayout(command);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().success()).isTrue();
        verify(settlementPayoutService).deposit(command);
    }

    @Test
    void 주문_결제가_성공하면_200과_결제_결과를_공통_응답으로_감싸_반환한다() {
        UUID orderId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        OrderPaymentApiCommand request = new OrderPaymentApiCommand(
                orderId,
                buyerId,
                12000L,
                Instant.parse("2026-04-01T10:00:00Z"),
                List.of(new OrderPaymentApiLineCommand(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        12000L,
                        1,
                        12000L
                ))
        );
        given(orderPaymentService.payOrder(request)).willReturn(new OrderPaymentApiResult(
                orderId,
                buyerId,
                12000L,
                "SUCCESS",
                null
        ));

        ResponseEntity<ApiResponse<OrderPaymentApiResult>> response = controller.payOrder(request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().success()).isTrue();
        assertThat(response.getBody().data()).isNotNull();
        assertThat(response.getBody().data().orderId()).isEqualTo(orderId);
        assertThat(response.getBody().data().status()).isEqualTo("SUCCESS");
        assertThat(response.getBody().error()).isNull();
    }
}
