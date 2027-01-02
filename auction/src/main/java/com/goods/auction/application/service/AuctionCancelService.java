package com.goods.auction.application.service;

import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.repository.AuctionRepository;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuctionCancelService {

    private final AuctionRepository auctionRepository;

    @Transactional
    public void cancel(UUID auctionId,
                       UUID requesterId,
                       LocalDateTime now)
    {
        Auction auction = auctionRepository.findByIdWithLock(auctionId);
        auction.cancel(requesterId, now);
    }
}
