package com.goods.auction.domain.entity;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.auction.common.exception.CustomException;
import com.goods.auction.common.exception.ErrorCode;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuctionTest {

    private static final LocalDateTime STARTED_AT = LocalDateTime.of(2027, 1, 1, 12, 0);

    private final UUID bidderId = UUID.randomUUID();

    private Auction ongoingAuction() {
        Auction auction = Auction.create(UUID.randomUUID(),
                                         "테스트 상품",
                                         "test/thumbnail.jpg",
                                         UUID.randomUUID(),
                                         new BigDecimal("10000"),
                                         new BigDecimal("1000"),
                                         STARTED_AT,
                                         STARTED_AT.plusHours(1));
        auction.start();
        return auction;
    }

    @Test
    void 확인_중인_입찰이_있으면_다시_입찰할_수_없다() {
        Auction auction = ongoingAuction();

        assertThatThrownBy(() -> auction.validatePendingBid(bidderId, new BigDecimal("12000"), null, true))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.PENDING_BID_EXISTS);
    }

    @Test
    void 현재_최고_입찰자는_다시_입찰할_수_없다() {
        Auction auction = ongoingAuction();

        assertThatThrownBy(() -> auction.validatePendingBid(bidderId, new BigDecimal("12000"), bidderId, false))
                .isInstanceOf(CustomException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.HIGHEST_BIDDER_CANNOT_REBID);
    }

    @Test
    void 확인_중인_입찰이_없으면_시작가로_첫_입찰을_할_수_있다() {
        Auction auction = ongoingAuction();

        assertThatCode(() -> auction.validatePendingBid(bidderId, new BigDecimal("10000"), null, false))
                .doesNotThrowAnyException();
    }
}
