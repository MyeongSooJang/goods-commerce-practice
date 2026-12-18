package com.goods.settlement.presentation.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.goods.common.security.auth.dto.AuthenticatedMember;
import com.goods.common.security.auth.enumtype.MemberRole;
import com.goods.settlement.application.dto.PagedResult;
import com.goods.settlement.application.dto.SellerSettlementDetailResult;
import com.goods.settlement.application.dto.SellerSettlementListItemResult;
import com.goods.settlement.application.service.SellerSettlementSearchService;
import com.goods.settlement.domain.enumtype.SettlementStatus;
import com.goods.settlement.presentation.dto.response.ApiResponse;
import com.goods.settlement.presentation.dto.response.PagedResponse;
import com.goods.settlement.presentation.dto.response.SellerSettlementDetailResponse;
import com.goods.settlement.presentation.dto.response.SellerSettlementListItemResponse;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class SellerSettlementControllerTest {

    private static final AuthenticatedMember SELLER =
            new AuthenticatedMember(UUID.randomUUID(), MemberRole.SELLER, UUID.randomUUID());
    private static final AuthenticatedMember USER =
            new AuthenticatedMember(UUID.randomUUID(), MemberRole.USER, UUID.randomUUID());

    @Mock
    private SellerSettlementSearchService sellerSettlementSearchService;

    @InjectMocks
    private SellerSettlementController sellerSettlementController;

    @Test
    void 판매자_정산_목록_조회가_유효하면_200과_목록을_반환한다() {
        when(sellerSettlementSearchService.findSettlements(
                SELLER.memberId(),
                SettlementStatus.COMPLETED,
                2026,
                3,
                0,
                20
        )).thenReturn(new PagedResult<>(
                List.of(new SellerSettlementListItemResult(
                        UUID.randomUUID(),
                        SELLER.memberId(),
                        2026,
                        3,
                        BigDecimal.valueOf(120000L),
                        BigDecimal.valueOf(12000L),
                        BigDecimal.valueOf(108000L),
                        BigDecimal.valueOf(108000L),
                        SettlementStatus.COMPLETED,
                        LocalDateTime.now(),
                        null,
                        LocalDateTime.now(),
                        LocalDateTime.now()
                )),
                0,
                20,
                1,
                1,
                false
        ));

        ResponseEntity<ApiResponse<PagedResponse<SellerSettlementListItemResponse>>> response =
                sellerSettlementController.findSettlements(SELLER, SettlementStatus.COMPLETED, 2026, 3, 0, 20);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().success()).isTrue();
        assertThat(response.getBody().data().items()).hasSize(1);
    }

    @Test
    void 판매자_정산_상세_조회가_유효하면_200을_반환한다() {
        UUID settlementId = UUID.randomUUID();
        when(sellerSettlementSearchService.findSettlementDetail(SELLER.memberId(), settlementId))
                .thenReturn(new SellerSettlementDetailResult(
                        settlementId,
                        SELLER.memberId(),
                        2026,
                        3,
                        BigDecimal.valueOf(120000L),
                        BigDecimal.valueOf(12000L),
                        BigDecimal.valueOf(108000L),
                        BigDecimal.valueOf(108000L),
                        SettlementStatus.COMPLETED,
                        LocalDateTime.now(),
                        null,
                        LocalDateTime.now(),
                        LocalDateTime.now(),
                        List.of()
                ));

        ResponseEntity<ApiResponse<SellerSettlementDetailResponse>> response =
                sellerSettlementController.findSettlementDetail(SELLER, settlementId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().success()).isTrue();
        verify(sellerSettlementSearchService).findSettlementDetail(SELLER.memberId(), settlementId);
    }

    @Test
    void 판매자_권한이_아니면_403을_던진다() {
        assertThatThrownBy(() -> sellerSettlementController.findSettlements(USER, null, null, null, 0, 20))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("403 FORBIDDEN");
    }
}
