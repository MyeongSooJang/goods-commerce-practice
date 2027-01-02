package com.goods.product.infrastructure.client;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.goods.product.common.exception.AuctionLookupFailedException;
import feign.FeignException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuctionClientAdapterTest {

    private final UUID productId = UUID.randomUUID();
    private final AuctionClient auctionClient = mock(AuctionClient.class);
    private final AuctionClientAdapter adapter = new AuctionClientAdapter(auctionClient);

    @Test
    void 경매_서비스가_응답하지_않으면_조회_실패로_알린다() {
        given(auctionClient.findAuctionStatus(productId)).willThrow(mock(FeignException.class));

        assertThatThrownBy(() -> adapter.findAuctionStatus(productId)).isInstanceOf(AuctionLookupFailedException.class);
    }

    @Test
    void 응답에_상태가_없으면_조회_실패로_알린다() {
        given(auctionClient.findAuctionStatus(productId)).willReturn(new AuctionStatusResponse(false, null));

        assertThatThrownBy(() -> adapter.findAuctionStatus(productId)).isInstanceOf(AuctionLookupFailedException.class);
    }
}
