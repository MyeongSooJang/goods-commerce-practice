package com.goods.payment.characterization;

import static com.goods.payment.characterization.PaymentLineFixture.line;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.goods.payment.domain.enumtype.EscrowStatus;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class SellerReturnRefundCharacterizationTest extends PaymentCharacterizationTest {

    @Test
    void 판매자가_반품을_확인하면_항목_금액_전체가_구매자_지갑으로_돌아오고_에스크로는_환불_상태가_된다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(30_000);
        UUID sellerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture returned = line(sellerId, 30_000);
        payWithWallet(orderId, buyerId, List.of(returned));

        // when
        confirmReturn(orderId, sellerId, returned.orderItemId());

        // then
        assertThat(balanceOf(buyerId)).isEqualTo(30_000);
        assertThat(escrowOf(orderId, returned.orderItemId()).getEscrowStatus()).isEqualTo(EscrowStatus.REFUNDED);
    }

    @Test
    void 다른_판매자의_항목은_반품_환불할_수_없다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(30_000);
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture returned = line(UUID.randomUUID(), 30_000);
        payWithWallet(orderId, buyerId, List.of(returned));

        // when
        confirmReturn(orderId, UUID.randomUUID(), returned.orderItemId());

        // then
        assertThat(balanceOf(buyerId)).isEqualTo(0);
        assertThat(escrowAmount(orderId, returned.orderItemId())).isEqualTo(30_000);
        assertThat(escrowOf(orderId, returned.orderItemId()).getEscrowStatus()).isEqualTo(EscrowStatus.HELD);
    }

    @Test
    void 같은_반품_환불_요청이_다시_와도_처음_결과를_돌려주고_한_번만_환불한다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(30_000);
        UUID sellerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        PaymentLineFixture returned = line(sellerId, 30_000);
        payWithWallet(orderId, buyerId, List.of(returned));
        confirmReturn(orderId, sellerId, returned.orderItemId(), requestId);

        // when
        ResultActions repeated = confirmReturn(orderId, sellerId, returned.orderItemId(), requestId);

        // then
        repeated.andExpect(status().isOk()).andExpect(jsonPath("$.data.refundStatus").value("SUCCEEDED"));
        assertThat(balanceOf(buyerId)).isEqualTo(30_000);
        assertThat(outboxCount("ORDER_REFUND_RESULT", orderId.toString())).isEqualTo(1);
    }

    private ResultActions confirmReturn(UUID orderId, UUID sellerId, UUID orderItemId) throws Exception {
        return confirmReturn(orderId, sellerId, orderItemId, UUID.randomUUID());
    }

    private ResultActions confirmReturn(UUID orderId, UUID sellerId, UUID orderItemId, UUID requestId) throws Exception {
        return mockMvc.perform(post("/internal/payments/seller/refunds/confirm")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "orderId": "%s",
                          "sellerMemberId": "%s",
                          "orderCancelRequestId": "%s",
                          "refundType": "PARTIAL",
                          "reason": "반품",
                          "items": [{"orderItemId": "%s"}]
                        }
                        """.formatted(orderId, sellerId, requestId, orderItemId)));
    }
}
