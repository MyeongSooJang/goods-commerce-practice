package com.goods.payment.presentation.controller;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.goods.common.security.auth.dto.AuthenticatedMember;
import com.goods.common.security.auth.enumtype.MemberRole;
import com.goods.common.security.exception.AuthorizationDeniedException;
import com.goods.payment.application.service.WithdrawService;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class WithdrawAdminControllerTest {

    private final WithdrawService withdrawService = mock(WithdrawService.class);
    private final WithdrawAdminController controller = new WithdrawAdminController(withdrawService);

    @Test
    void 관리자가_아니면_송금_계좌를_조회할_수_없다() {
        AuthenticatedMember member = new AuthenticatedMember(UUID.randomUUID(), MemberRole.USER, UUID.randomUUID());

        assertThatThrownBy(() -> controller.findTransferAccount(member, UUID.randomUUID()))
                .isInstanceOf(AuthorizationDeniedException.class);
        verifyNoInteractions(withdrawService);
    }
}
