package com.goods.product.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** 카테고리 등록 입력. Controller가 요청 본문으로 그대로 받는다. */
public record CategoryCreateCommand(
        @NotBlank(message = "카테고리명은 필수입니다")
        String name,

        String description,

        @NotNull(message = "정렬순서는 필수입니다")
        Integer sortOrder,

        UUID parentId
) {
}
