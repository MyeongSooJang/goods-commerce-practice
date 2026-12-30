package com.goods.payment.characterization;

import static com.goods.payment.characterization.PaymentLineFixture.line;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.goods.payment.domain.enumtype.EscrowStatus;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class WalletOrderPaymentCharacterizationTest extends PaymentCharacterizationTest {

    @Test
    void 지갑으로_결제하면_구매자_잔액이_줄고_항목마다_판매자_몫이_보관된다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(50_000);
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture first = line(22_000);
        PaymentLineFixture second = line(28_000);

        // when
        payWithWallet(orderId, buyerId, List.of(first, second));

        // then
        assertThat(balanceOf(buyerId)).isEqualTo(0);
        assertThat(escrowAmount(orderId, first.orderItemId())).isEqualTo(22_000);
        assertThat(escrowAmount(orderId, second.orderItemId())).isEqualTo(28_000);
        assertThat(escrowsOf(orderId)).allMatch(escrow -> escrow.getEscrowStatus() == EscrowStatus.HELD);
    }

    @Test
    void 같은_주문의_지갑_결제가_다시_와도_한_번만_차감된다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(50_000);
        UUID orderId = UUID.randomUUID();
        List<PaymentLineFixture> lines = List.of(line(22_000));
        payWithWallet(orderId, buyerId, lines);

        // when
        payWithWallet(orderId, buyerId, lines);

        // then
        assertThat(balanceOf(buyerId)).isEqualTo(28_000);
    }

    @Test
    void 지갑_결제를_한_항목만_취소하면_그_금액이_지갑으로_돌아오고_그_항목의_판매자_몫만_환불된다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(50_000);
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture canceled = line(22_000);
        PaymentLineFixture kept = line(28_000);
        payWithWallet(orderId, buyerId, List.of(canceled, kept));

        // when
        cancel(orderId, buyerId, UUID.randomUUID(), canceled.orderItemId(), 22_000);

        // then
        assertThat(balanceOf(buyerId)).isEqualTo(22_000);
        assertThat(escrowOf(orderId, canceled.orderItemId()).getEscrowStatus()).isEqualTo(EscrowStatus.REFUNDED);
        assertThat(escrowAmount(orderId, kept.orderItemId())).isEqualTo(28_000);
        assertThat(escrowOf(orderId, kept.orderItemId()).getEscrowStatus()).isEqualTo(EscrowStatus.HELD);
        assertThat(refundResultStatus(orderId)).isEqualTo("SUCCESS");
    }

    @Test
    void 같은_취소_요청이_두_번_와도_한_번만_환불된다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(50_000);
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture canceled = line(22_000);
        UUID cancelRequestId = UUID.randomUUID();
        payWithWallet(orderId, buyerId, List.of(canceled, line(28_000)));
        cancel(orderId, buyerId, cancelRequestId, canceled.orderItemId(), 22_000);

        // when
        cancel(orderId, buyerId, cancelRequestId, canceled.orderItemId(), 22_000);

        // then
        assertThat(balanceOf(buyerId)).isEqualTo(22_000);
    }

    private void cancel(UUID orderId, UUID buyerId, UUID cancelRequestId, UUID itemId, long amount) throws Exception {
        mockMvc.perform(post("/internal/payments/cancellations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "orderId": "%s",
                                  "buyerMemberId": "%s",
                                  "orderCancelRequestId": "%s",
                                  "refundType": "PARTIAL",
                                  "reason": "단순 변심",
                                  "items": [{"orderItemId": "%s", "refundAmount": %d}]
                                }
                                """.formatted(orderId, buyerId, cancelRequestId, itemId, amount)))
                .andExpect(status().isOk());
    }
}
