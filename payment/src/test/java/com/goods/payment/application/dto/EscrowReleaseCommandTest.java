package com.goods.payment.application.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.payment.common.exception.ErrorCode;
import com.goods.payment.common.exception.InvalidOrderPaymentRequestException;
import com.goods.payment.domain.enumtype.ConfirmationType;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EscrowReleaseCommandTest {

    @Test
    void 필수값이_모두_있으면_만들어진다() {
        UUID orderId = UUID.randomUUID();
        UUID sellerMemberId = UUID.randomUUID();

        EscrowReleaseCommand command = new EscrowReleaseCommand(orderId, sellerMemberId, ConfirmationType.MANUAL, null, null);

        assertThat(command.orderId()).isEqualTo(orderId);
        assertThat(command.sellerMemberId()).isEqualTo(sellerMemberId);
    }

    @Test
    void 경매_ID와_구매자가_모두_있어야_경매_구매다() {
        UUID auctionId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();

        assertThat(command(auctionId, buyerId).isAuctionPurchase()).isTrue();
        assertThat(command(null, buyerId).isAuctionPurchase()).isFalse();
        assertThat(command(auctionId, null).isAuctionPurchase()).isFalse();
    }

    private EscrowReleaseCommand command(UUID auctionId, UUID buyerId) {
        return new EscrowReleaseCommand(UUID.randomUUID(),
                                        UUID.randomUUID(),
                                        ConfirmationType.MANUAL,
                                        auctionId,
                                        buyerId);
    }

    @Test
    void 주문_ID가_없으면_만들_수_없다() {
        assertThatThrownBy(() -> new EscrowReleaseCommand(null, UUID.randomUUID(), ConfirmationType.MANUAL, null, null))
                .isInstanceOf(InvalidOrderPaymentRequestException.class)
                .hasMessage("주문 ID는 필수입니다.")
                .extracting("errorCode")
                .isEqualTo(ErrorCode.INVALID_ORDER_PAYMENT_REQUEST);
    }

    @Test
    void 판매자_회원_ID가_없으면_만들_수_없다() {
        assertThatThrownBy(() -> new EscrowReleaseCommand(UUID.randomUUID(), null, ConfirmationType.MANUAL, null, null))
                .isInstanceOf(InvalidOrderPaymentRequestException.class)
                .hasMessage("판매자 회원 ID는 필수입니다.");
    }

    @Test
    void 구매_확정_유형이_없으면_만들_수_없다() {
        assertThatThrownBy(() -> new EscrowReleaseCommand(UUID.randomUUID(), UUID.randomUUID(), null, null, null))
                .isInstanceOf(InvalidOrderPaymentRequestException.class)
                .hasMessage("구매 확정 유형은 필수입니다.");
    }
}
