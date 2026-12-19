package com.goods.payment.characterization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;

import com.goods.payment.application.dto.OrderPaymentApiCommand;
import com.goods.payment.application.dto.OrderPaymentApiLineCommand;
import com.goods.payment.application.dto.OrderPaymentApiResult;
import com.goods.payment.application.service.OrderPaymentService;
import com.goods.payment.domain.repository.EscrowRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

class OrderPaymentRollbackTest extends PaymentCharacterizationTest {

    @Autowired
    private OrderPaymentService orderPaymentService;

    @MockitoSpyBean
    private EscrowRepository escrowRepositorySpy;

    @Test
    void 지갑을_차감한_뒤_에스크로_저장이_실패하면_차감이_되돌려지고_실패로_응답한다() {
        UUID buyerId = memberWithBalance(20_000);
        UUID orderId = UUID.randomUUID();
        BigDecimal price = BigDecimal.valueOf(12_000);
        doThrow(new IllegalStateException("에스크로 저장 실패")).when(escrowRepositorySpy).saveAll(anyList());
        OrderPaymentApiCommand request = new OrderPaymentApiCommand(
                orderId,
                buyerId,
                price,
                Instant.parse("2026-12-01T00:00:00Z"),
                List.of(new OrderPaymentApiLineCommand(UUID.randomUUID(), UUID.randomUUID(), price, 1, price)));

        OrderPaymentApiResult result = orderPaymentService.payOrder(request);

        assertThat(result.status()).isEqualTo("FAILED");
        assertThat(balanceOf(buyerId)).isEqualTo(20_000);
        assertThat(outboxCount("ORDER_PAYMENT_RESULT", orderId.toString())).isEqualTo(1);
    }
}
