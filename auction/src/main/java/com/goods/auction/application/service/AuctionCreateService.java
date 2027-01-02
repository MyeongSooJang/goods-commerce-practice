package com.goods.auction.application.service;

import com.goods.auction.application.dto.AuctionCreateCommand;
import com.goods.auction.application.port.ProductPort;
import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.model.AuctionProduct;
import com.goods.auction.domain.model.Money;
import com.goods.auction.domain.repository.AuctionRepository;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuctionCreateService {

    private final AuctionRepository auctionRepository;
    private final ProductPort productPort;

    public Auction create(UUID sellerId, AuctionCreateCommand command) {
        AuctionProduct product = productPort.findProduct(command.productId());
        product.validateAuctionable(sellerId, auctionRepository.existsInProgressByProductId(command.productId()));

        LocalDateTime scheduledCloseAt = command.startedAt().plusMinutes(command.durationMinutes());

        Auction auction = Auction.create(
                command.productId(),
                command.productTitle(),
                command.thumbnailKey(),
                sellerId,
                new Money(command.startPrice()),
                new Money(command.bidUnit()),
                command.startedAt(),
                scheduledCloseAt
        );

        Auction saved = auctionRepository.save(auction);

        log.info("Auction created: auctionId={}, productId={}, sellerId={}, startedAt={}, scheduledCloseAt={}",
                saved.getAuctionId(), saved.getProductId(), sellerId, saved.getStartedAt(), saved.getScheduledCloseAt());

        return saved;
    }
}
