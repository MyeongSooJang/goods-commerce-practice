package com.goods.payment.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import com.goods.payment.application.dto.OrderPaymentApiCommand;
import com.goods.payment.application.dto.OrderPaymentApiLineCommand;
import com.goods.payment.application.dto.OrderPaymentApiResult;
import com.goods.payment.application.dto.OrderPaymentCommand;
import com.goods.payment.application.dto.OrderPaymentFailureCode;
import com.goods.payment.application.port.PaymentEventPort;
import com.goods.payment.common.exception.InsufficientWalletBalanceException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrderPaymentApiServiceTest {

    @Mock
    private OrderPaymentService orderPaymentService;

    @Mock
    private PaymentEventPort paymentEventPort;

    @InjectMocks
    private OrderPaymentApiService orderPaymentApiService;

    @Test
    void 지갑_잔액이_부족하면_잔액_부족_실패로_응답한다() {
        // given
        BigDecimal price = BigDecimal.valueOf(12_000L);
        OrderPaymentApiCommand request = new OrderPaymentApiCommand(
                UUID.randomUUID(),
                UUID.randomUUID(),
                price,
                Instant.parse("2026-12-01T00:00:00Z"),
                List.of(new OrderPaymentApiLineCommand(UUID.randomUUID(), UUID.randomUUID(), price, 1, price))
        );
        given(orderPaymentService.payOrder(any(OrderPaymentCommand.class)))
                .willThrow(new InsufficientWalletBalanceException());

        // when
        OrderPaymentApiResult result = orderPaymentApiService.payOrder(request);

        // then
        assertThat(result.status()).isEqualTo("FAILED");
        assertThat(result.reasonCode()).isEqualTo(OrderPaymentFailureCode.INSUFFICIENT_BALANCE.name());
    }
}
