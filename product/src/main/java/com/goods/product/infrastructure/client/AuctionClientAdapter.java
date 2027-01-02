package com.goods.product.infrastructure.client;

import com.goods.product.application.port.AuctionPort;
import com.goods.product.common.exception.AuctionLookupFailedException;
import com.goods.product.domain.model.ProductAuctionStatus;
import feign.FeignException;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class AuctionClientAdapter implements AuctionPort {

    private final AuctionClient auctionClient;

    @Override
    public ProductAuctionStatus findAuctionStatus(UUID productId) {
        return Optional.ofNullable(requestStatus(productId).data())
                .orElseThrow(AuctionLookupFailedException::new);
    }

    private AuctionStatusResponse requestStatus(UUID productId) {
        try {
            return auctionClient.findAuctionStatus(productId);
        } catch (FeignException e) {
            log.error("경매 상태 조회에 실패했습니다. productId={}, status={}", productId, e.status(), e);
            throw new AuctionLookupFailedException();
        }
    }
}
