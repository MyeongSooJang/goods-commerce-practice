package com.goods.payment.characterization;

import static com.goods.payment.characterization.PaymentLineFixture.line;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.goods.payment.common.exception.PaymentGatewayException;
import com.goods.payment.domain.enumtype.EscrowStatus;
import com.goods.payment.domain.service.OrderPaymentValidationData;
import com.goods.payment.domain.service.OrderPaymentValidationItemData;
import com.goods.payment.domain.service.TossPaymentGateway.TossPaymentCancellation;
import com.goods.payment.domain.service.TossPaymentGateway.TossPaymentConfirmation;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class CardPaymentCharacterizationTest extends PaymentCharacterizationTest {

    private static final String PAYMENT_KEY = "test-payment-key";

    @Test
    void 카드_승인이_성공하면_항목마다_판매자_몫이_보관되고_카드_결제로_조회된다() throws Exception {
        // given
        UUID buyerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture first = line(22_000);
        PaymentLineFixture second = line(28_000);
        orderValidatesAs(orderId, buyerId, List.of(first, second));
        tossApproves(orderId, 50_000);

        // when
        confirmCard(orderId, buyerId, 50_000);

        // then
        assertThat(escrowAmount(orderId, first.orderItemId())).isEqualTo(22_000);
        assertThat(escrowAmount(orderId, second.orderItemId())).isEqualTo(28_000);
        assertThat(escrowsOf(orderId)).allMatch(escrow -> escrow.getEscrowStatus() == EscrowStatus.HELD);
        mockMvc.perform(asMember(get("/api/payments/orders/{orderId}", orderId), buyerId, "USER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.paymentMethod").value("CARD"))
                .andExpect(jsonPath("$.data.totalAmount").value(50_000));
    }

    @Test
    void 카드_승인이_실패하면_판매자_몫이_보관되지_않는다() throws Exception {
        // given
        UUID buyerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        orderValidatesAs(orderId, buyerId, List.of(line(50_000)));
        given(tossPaymentGateway.confirm(anyString(), anyString(), anyLong()))
                .willThrow(new PaymentGatewayException("승인 거절"));

        // when
        mockMvc.perform(asMember(post("/api/payments/card/confirm"), buyerId, "USER")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cardConfirmBody(orderId, 50_000)));

        // then
        assertThat(escrowsOf(orderId)).isEmpty();
    }

    @Test
    void 카드_결제를_한_항목만_취소하면_그_금액만큼_카드를_취소하고_그_항목의_판매자_몫만_환불된다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(0);
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture canceled = line(22_000);
        PaymentLineFixture kept = line(28_000);
        orderValidatesAs(orderId, buyerId, List.of(canceled, kept));
        tossApproves(orderId, 50_000);
        confirmCard(orderId, buyerId, 50_000);
        given(tossPaymentGateway.cancel(eq(PAYMENT_KEY), anyString(), anyLong(), any()))
                .willReturn(new TossPaymentCancellation(PAYMENT_KEY, 22_000L, FIXED_AT));

        // when
        mockMvc.perform(post("/api/payments/cancellations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "orderId": "%s",
                                  "buyerMemberId": "%s",
                                  "orderCancelRequestId": "%s",
                                  "refundType": "PARTIAL",
                                  "reason": "단순 변심",
                                  "items": [{"orderItemId": "%s", "refundAmount": 22000}]
                                }
                                """.formatted(orderId, buyerId, UUID.randomUUID(), canceled.orderItemId())))
                .andExpect(status().isOk());

        // then
        verify(tossPaymentGateway).cancel(eq(PAYMENT_KEY), anyString(), eq(22_000L), any());
        assertThat(balanceOf(buyerId)).isEqualTo(0);
        assertThat(escrowOf(orderId, canceled.orderItemId()).getEscrowStatus()).isEqualTo(EscrowStatus.REFUNDED);
        assertThat(escrowAmount(orderId, kept.orderItemId())).isEqualTo(28_000);
    }

    private void orderValidatesAs(UUID orderId, UUID buyerId, List<PaymentLineFixture> lines) {
        List<OrderPaymentValidationItemData> items = lines.stream()
                .map(line -> new OrderPaymentValidationItemData(
                        line.orderItemId(), line.sellerId(), BigDecimal.valueOf(line.amount())))
                .toList();
        given(orderPaymentValidationGateway.validate(eq(orderId), eq(buyerId), any()))
                .willReturn(new OrderPaymentValidationData(items));
    }

    private void tossApproves(UUID orderId, long amount) {
        given(tossPaymentGateway.confirm(eq(PAYMENT_KEY), eq(orderId.toString()), anyLong()))
                .willReturn(new TossPaymentConfirmation(
                        PAYMENT_KEY, orderId.toString(), amount, FIXED_AT, "카드", null, "신한"));
    }

    private void confirmCard(UUID orderId, UUID buyerId, long amount) throws Exception {
        mockMvc.perform(asMember(post("/api/payments/card/confirm"), buyerId, "USER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cardConfirmBody(orderId, amount)))
                .andExpect(status().isOk());
    }

    private String cardConfirmBody(UUID orderId, long amount) {
        return """
                {"orderId": "%s", "paymentKey": "%s", "amount": %d}
                """.formatted(orderId, PAYMENT_KEY, amount);
    }
}
