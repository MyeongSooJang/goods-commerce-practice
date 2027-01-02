package com.goods.auction.application.dto;

public record ProductAuctionStatusResult(
        boolean editable,
        boolean deletable,
        boolean convertible
) {
}
