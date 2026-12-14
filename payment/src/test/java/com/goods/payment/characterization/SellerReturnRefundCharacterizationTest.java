package com.goods.payment.characterization;

import static com.goods.payment.characterization.PaymentLineFixture.line;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.goods.payment.domain.enumtype.EscrowStatus;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

class SellerReturnRefundCharacterizationTest extends PaymentCharacterizationTest {

    @Test
    void 판매자가_반품을_확인하면_항목_금액에서_왕복_배송비_6000원을_뺀_금액이_구매자_지갑으로_돌아온다() throws Exception {
        // given
        UUID buyerId = memberWithBalance(30_000);
        UUID sellerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture returned = line(sellerId, 30_000);
        payWithWallet(orderId, buyerId, List.of(returned));

        // when
        confirmReturn(orderId, sellerId, returned.orderItemId());

        // then
        assertThat(balanceOf(buyerId)).isEqualTo(24_000);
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

    private ResultActions confirmReturn(UUID orderId, UUID sellerId, UUID orderItemId) throws Exception {
        return mockMvc.perform(asMember(post("/api/payments/seller/refunds/confirm"), sellerId, "SELLER")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "orderId": "%s",
                          "orderCancelRequestId": "%s",
                          "refundType": "PARTIAL",
                          "reason": "반품",
                          "items": [{"orderItemId": "%s"}]
                        }
                        """.formatted(orderId, UUID.randomUUID(), orderItemId)));
    }
}
