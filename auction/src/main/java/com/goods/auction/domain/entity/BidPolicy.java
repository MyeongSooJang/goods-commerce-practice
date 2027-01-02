package com.goods.auction.domain.entity;


import com.goods.auction.domain.model.Money;
import org.springframework.stereotype.Component;

@Component
public class BidPolicy {
    private static final long FEE_RATE_PERCENT = 10L;

    public static Money calculateBidFee(Money bidPrice) {
        return bidPrice.percent(FEE_RATE_PERCENT);
    }

    public static Money calculateRemainingPayment(Money finalPrice) {
        return finalPrice.minus(calculateBidFee(finalPrice));
    }
}
