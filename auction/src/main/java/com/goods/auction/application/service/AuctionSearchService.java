package com.goods.auction.application.service;

import com.goods.auction.application.dto.AuctionSellerBlockingResult;
import com.goods.auction.application.dto.ProductAuctionStatusResult;
import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.enumtype.AuctionStatus;
import com.goods.auction.domain.model.ProductAuctions;
import com.goods.auction.domain.repository.AuctionRepository;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuctionSearchService {

    private static final int MAX_PAGE_SIZE = 100;

    private final AuctionRepository auctionRepository;

    public Auction findById(UUID auctionId) {
        return auctionRepository.findById(auctionId);
    }

    public Page<Auction> search(AuctionStatus status, int page, int size) {
        return findAuctions(status, page, size);
    }

    public AuctionSellerBlockingResult findSellerBlocking(UUID sellerId) {
        return new AuctionSellerBlockingResult(
                auctionRepository.existsBySellerIdAndStatus(sellerId, AuctionStatus.WAITING),
                auctionRepository.existsBySellerIdAndStatus(sellerId, AuctionStatus.ONGOING),
                auctionRepository.existsBySellerIdAndStatus(sellerId, AuctionStatus.PENDING_PAYMENT)
        );
    }

    public ProductAuctionStatusResult findProductStatus(UUID productId, LocalDateTime now) {
        ProductAuctions auctions = new ProductAuctions(auctionRepository.findAllByProductId(productId));
        return new ProductAuctionStatusResult(auctions.isProductEditableAt(now),
                                              auctions.isProductDeletable(),
                                              auctions.isProductConvertible());
    }

    private Page<Auction> findAuctions(AuctionStatus status, int page, int size) {
        int normalizedPage = Math.max(page, 0);
        int normalizedSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        PageRequest pageRequest = PageRequest.of(
                normalizedPage,
                normalizedSize,
                Sort.by(Sort.Direction.DESC, "createdAt")
        );

        return auctionRepository.findAllByStatus(status, pageRequest);
    }

}
