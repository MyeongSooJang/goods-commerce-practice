package com.goods.settlement.application.service;

import static com.goods.settlement.domain.entity.SettlementFixture.NOW;
import static com.goods.settlement.domain.entity.SettlementFixture.processingSettlement;
import static com.goods.settlement.domain.entity.SettlementFixture.settlementItem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.goods.settlement.application.dto.PagedResult;
import com.goods.settlement.application.dto.SellerSettlementDetailResult;
import com.goods.settlement.application.dto.SellerSettlementListItemResult;
import com.goods.settlement.common.exception.CustomException;
import com.goods.settlement.domain.entity.Settlement;
import com.goods.settlement.domain.entity.SettlementItem;
import com.goods.settlement.domain.enumtype.SettlementStatus;
import com.goods.settlement.domain.repository.SettlementItemRepository;
import com.goods.settlement.domain.repository.SettlementRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

@ExtendWith(MockitoExtension.class)
class SellerSettlementSearchServiceTest {

    @Mock
    private SettlementRepository settlementRepository;

    @Mock
    private SettlementItemRepository settlementItemRepository;

    private SellerSettlementSearchService sellerSettlementSearchService;

    @BeforeEach
    void setUp() {
        sellerSettlementSearchService = new SellerSettlementSearchService(
                settlementRepository,
                settlementItemRepository
        );
    }

    @Test
    void 판매자의_정산_목록을_조건에_맞게_페이지로_조회한다() {
        UUID sellerId = UUID.randomUUID();
        Settlement settlement = processingSettlement(sellerId, 120_000);
        when(settlementRepository.findBySellerIdWithFilters(
                sellerId,
                SettlementStatus.PROCESSING,
                2026,
                3,
                PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "requestedAt"))
        )).thenReturn(new PageImpl<>(List.of(settlement)));

        PagedResult<SellerSettlementListItemResult> result = sellerSettlementSearchService.findSettlements(
                sellerId,
                SettlementStatus.PROCESSING,
                2026,
                3,
                0,
                20
        );

        assertThat(result.items()).hasSize(1);
        assertThat(result.items().getFirst().settlementStatus()).isEqualTo(SettlementStatus.PROCESSING);
        assertThat(result.items().getFirst().finalSettlementAmount()).isEqualByComparingTo(BigDecimal.valueOf(108_000));
    }

    @Test
    void 정산_상세는_정산과_포함된_항목을_함께_돌려준다() {
        UUID sellerId = UUID.randomUUID();
        Settlement settlement = processingSettlement(sellerId, 120_000);
        SettlementItem item = settlementItem(sellerId, 50_000);
        when(settlementRepository.findBySettlementIdAndSellerId(settlement.getSettlementId(), sellerId))
                .thenReturn(Optional.of(settlement));
        when(settlementItemRepository.findAllBySettlementIdOrderByReleasedAtDesc(settlement.getSettlementId()))
                .thenReturn(List.of(item));

        SellerSettlementDetailResult result =
                sellerSettlementSearchService.findSettlementDetail(sellerId, settlement.getSettlementId());

        assertThat(result.settlementId()).isEqualTo(settlement.getSettlementId());
        assertThat(result.items()).hasSize(1);
        assertThat(result.items().getFirst().grossAmount()).isEqualByComparingTo(BigDecimal.valueOf(50_000));
    }

    @Test
    void 본인의_정산이_아니면_정산_상세를_찾을_수_없다() {
        UUID sellerId = UUID.randomUUID();
        UUID settlementId = UUID.randomUUID();
        when(settlementRepository.findBySettlementIdAndSellerId(settlementId, sellerId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> sellerSettlementSearchService.findSettlementDetail(sellerId, settlementId))
                .isInstanceOf(CustomException.class)
                .hasMessageContaining("정산 정보를 찾을 수 없습니다.");
    }
}
