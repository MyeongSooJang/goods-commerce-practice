package com.goods.order.application.dto;

import com.goods.order.domain.enumtype.RequesterType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/** 주문 취소·반품 신청 입력. Controller가 요청 본문으로 그대로 받는다. */
public record OrderCancelCommand(
        @NotEmpty(message = "처리할 주문 상품을 1개 이상 선택해주세요.")
        @Valid
        List<ClaimItemCommand> items,

        @NotNull
        RequesterType requesterType,

        Boolean auctionDepositForfeitAcknowledged
) {
}
