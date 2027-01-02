package com.goods.order.presentation.controller;

import com.goods.common.security.auth.constant.AuthHeaders;
import com.goods.common.security.auth.enumtype.MemberRole;
import com.goods.common.security.auth.resolver.CurrentMemberArgumentResolver;
import com.goods.order.application.service.OrderRefundService;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.common.exception.GlobalExceptionHandler;
import com.goods.order.domain.enumtype.RefundStatus;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.UUID;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class OrderAdminControllerTest {

    private final OrderRefundService orderRefundService = mock(OrderRefundService.class);
    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new OrderAdminController(orderRefundService))
            .setCustomArgumentResolvers(new CurrentMemberArgumentResolver())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    private final UUID memberId = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();

    @Test
    void 관리자가_아니면_403을_반환한다() throws Exception {
        mockMvc.perform(retryRequest(MemberRole.SELLER))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("COMMON_403_1"));
        verifyNoInteractions(orderRefundService);
    }

    @Test
    void 관리자의_재요청은_환불_결과_상태를_반환한다() throws Exception {
        // given
        given(orderRefundService.retryPaymentRefund(orderId, memberId)).willReturn(RefundStatus.PROCESSING);

        // when & then
        mockMvc.perform(retryRequest(MemberRole.ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value("PROCESSING"));
    }

    @Test
    void 다시_요청할_수_없는_환불이면_409를_반환한다() throws Exception {
        // given
        given(orderRefundService.retryPaymentRefund(orderId, memberId))
                .willThrow(new CustomException(ErrorCode.PAYMENT_REFUND_NOT_RETRYABLE));

        // when & then
        mockMvc.perform(retryRequest(MemberRole.ADMIN))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("PAYMENT_409_4"));
    }

    private MockHttpServletRequestBuilder retryRequest(MemberRole role) {
        return post("/api/admin/orders/{orderId}/payment-refund/retry", orderId)
                .header(AuthHeaders.MEMBER_ID, memberId.toString())
                .header(AuthHeaders.MEMBER_ROLE, role.name())
                .header(AuthHeaders.SESSION_ID, UUID.randomUUID().toString());
    }
}
