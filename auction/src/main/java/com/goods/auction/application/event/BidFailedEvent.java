package com.goods.auction.application.event;

import com.goods.auction.domain.enumtype.BidFailureReason;
import java.util.UUID;

public record BidFailedEvent(
        UUID bidderId,
        BidFailureReason reason
) {
}
