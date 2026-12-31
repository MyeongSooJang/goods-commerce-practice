package com.goods.order.application.dto;

import com.goods.order.domain.enumtype.InspectionResult;
import com.goods.order.domain.enumtype.ResponsibilityType;
import jakarta.validation.constraints.NotNull;

/** 반품 검수 입력. Controller가 요청 본문으로 그대로 받는다. */
public record ReturnInspectCommand(
        @NotNull(message = "검수 결과를 선택해주세요.")
        InspectionResult inspectionResult,

        ResponsibilityType responsibilityType,

        String rejectReason
) {

    public boolean isPass() {
        return inspectionResult == InspectionResult.PASS;
    }
}
