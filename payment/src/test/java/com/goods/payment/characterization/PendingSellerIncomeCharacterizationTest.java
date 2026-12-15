package com.goods.payment.characterization;

import static com.goods.payment.characterization.PaymentLineFixture.line;
import static org.assertj.core.api.Assertions.assertThat;

import com.goods.payment.domain.entity.Escrow;
import com.goods.payment.domain.model.Money;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

class PendingSellerIncomeCharacterizationTest extends PaymentCharacterizationTest {

    @Test
    void 보관_중이거나_환불_처리_중인_에스크로는_정산_대기로_조회된다() throws Exception {
        // given
        UUID sellerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture held = line(sellerId, 22_000);
        PaymentLineFixture processing = line(sellerId, 28_000);
        payWithWallet(orderId, memberWithBalance(50_000), List.of(held, processing));
        Escrow processingEscrow = escrowOf(orderId, processing.orderItemId());
        processingEscrow.startRefund();
        escrowRepository.save(processingEscrow);

        // when
        List<UUID> pendingOrderItemIds = escrowRepository.findPendingBySellerMemberId(sellerId, PageRequest.of(0, 10))
                .map(Escrow::getOrderItemId)
                .toList();

        // then
        assertThat(pendingOrderItemIds).containsExactlyInAnyOrder(held.orderItemId(), processing.orderItemId());
        assertThat(escrowRepository.existsPendingBySellerMemberId(sellerId)).isTrue();
    }

    @Test
    void 환불된_에스크로만_있으면_정산_대기가_없다() throws Exception {
        // given
        UUID sellerId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        PaymentLineFixture refunded = line(sellerId, 22_000);
        payWithWallet(orderId, memberWithBalance(22_000), List.of(refunded));
        Escrow escrow = escrowOf(orderId, refunded.orderItemId());
        escrow.refund(new Money(22_000), FIXED_AT);
        escrowRepository.save(escrow);

        // then
        assertThat(escrowRepository.existsPendingBySellerMemberId(sellerId)).isFalse();
    }
}
