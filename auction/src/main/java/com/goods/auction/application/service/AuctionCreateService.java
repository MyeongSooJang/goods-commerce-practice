package com.goods.auction.application.service;

import com.goods.auction.application.dto.AuctionCreateCommand;
import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.repository.AuctionRepository;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class AuctionCreateService {

    private final AuctionRepository auctionRepository;

    public Auction create(UUID sellerId, AuctionCreateCommand command) {
        LocalDateTime scheduledCloseAt = command.startedAt().plusMinutes(command.durationMinutes());

        Auction auction = Auction.create(
                command.productId(),
                command.productTitle(),
                command.thumbnailKey(),
                sellerId,
                command.startPrice(),
                command.bidUnit(),
                command.startedAt(),
                scheduledCloseAt
        );

        Auction saved = auctionRepository.save(auction);

        log.info("Auction created: auctionId={}, productId={}, sellerId={}, startedAt={}, scheduledCloseAt={}",
                saved.getAuctionId(), saved.getProductId(), sellerId, saved.getStartedAt(), saved.getScheduledCloseAt());

        return saved;
    }
}
