package com.goods.payment.application.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.goods.payment.common.exception.CustomException;
import com.goods.payment.common.exception.ErrorCode;
import com.goods.payment.common.exception.InvalidAuctionBidFeeRequestException;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("AuctionDepositCommand 테스트")
class AuctionDepositCommandTest {

    private final UUID bidId = UUID.randomUUID();
    private final UUID auctionId = UUID.randomUUID();
    private final UUID highestBidderId = UUID.randomUUID();

    @Test
    @DisplayName("경매 ID가 없으면 InvalidAuctionBidFeeRequestException이 발생한다")
    void create_nullAuctionId_throwsException() {
        assertThatThrownBy(() -> new AuctionDepositCommand(bidId, null, highestBidderId, 1_000L))
                .isInstanceOf(InvalidAuctionBidFeeRequestException.class)
                .extracting(exception -> ((CustomException) exception).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_AUCTION_BID_FEE_REQUEST);
    }

    @Test
    @DisplayName("최고 입찰자 ID가 없으면 InvalidAuctionBidFeeRequestException이 발생한다")
    void create_nullHighestBidderId_throwsException() {
        assertThatThrownBy(() -> new AuctionDepositCommand(bidId, auctionId, null, 1_000L))
                .isInstanceOf(InvalidAuctionBidFeeRequestException.class)
                .extracting(exception -> ((CustomException) exception).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_AUCTION_BID_FEE_REQUEST);
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L})
    @DisplayName("예치금이 0 이하면 InvalidAuctionBidFeeRequestException이 발생한다")
    void create_nonPositiveFee_throwsException(long fee) {
        assertThatThrownBy(() -> new AuctionDepositCommand(bidId, auctionId, highestBidderId, fee))
                .isInstanceOf(InvalidAuctionBidFeeRequestException.class)
                .extracting(exception -> ((CustomException) exception).getErrorCode())
                .isEqualTo(ErrorCode.INVALID_AUCTION_BID_FEE_REQUEST);
    }

    @Test
    @DisplayName("예치금이 1이면 생성된다")
    void create_minimumFee_succeeds() {
        AuctionDepositCommand command = new AuctionDepositCommand(bidId, auctionId, highestBidderId, 1L);

        assertThat(command.highestBidderFee()).isEqualTo(1L);
    }
}
