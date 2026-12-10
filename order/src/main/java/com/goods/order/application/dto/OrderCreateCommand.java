package com.goods.order.application.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/** 일반 주문 생성 입력. Controller가 요청 본문으로 그대로 받는다. */
public record OrderCreateCommand(

        @NotBlank(message = "주소를 입력해주세요.")
        String address,

        @NotBlank(message = "상세 주소를 입력해주세요.")
        String addressDetail,

        @NotBlank(message = "우편 번호를 입력해주세요.")
        String zipCode,

        @NotBlank(message = "받는 사람을 입력해주세요")
        String receiver,

        @NotBlank(message = "받는 사람의 휴대폰 번호를 입력해주세요")
        String receiverPhone,

        @NotEmpty(message = "주문 상품은 최소 1개 이상이어야 합니다.")
        @Valid
        List<OrderItemCreateCommand> orderItemRequest
) {
}
