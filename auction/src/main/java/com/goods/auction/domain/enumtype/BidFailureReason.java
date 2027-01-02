package com.goods.auction.domain.enumtype;

import java.util.Arrays;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum BidFailureReason {

    INSUFFICIENT_BALANCE("INSUFFICIENT_WALLET_BALANCE", "입찰에 실패했습니다. 잔액을 확인해주세요."),
    HIGHER_BID_EXISTS("AUCTION_DEPOSIT_NOT_HIGHER", "입찰에 실패했습니다. 이미 같거나 더 높은 입찰이 있습니다."),
    UNKNOWN("", "입찰에 실패했습니다. 잠시 후 다시 시도해주세요.");

    private final String paymentErrorCode;
    private final String bidderMessage;

    public static BidFailureReason from(String paymentErrorCode) {
        return Arrays.stream(values())
                .filter(reason -> reason.paymentErrorCode.equals(paymentErrorCode))
                .findFirst()
                .orElse(UNKNOWN);
    }
}
