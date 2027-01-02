package com.goods.auction.infrastructure.repository;

import com.goods.auction.domain.entity.Bid;
import com.goods.auction.domain.enumtype.BidStatus;
import com.goods.auction.domain.repository.BidRepository;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class BidRepositoryImpl implements BidRepository {

    private final BidJpaRepository jpaRepository;

    @Override
    public Bid save(Bid bid) {
        return jpaRepository.save(bid);
    }

    @Override
    public Optional<Bid> findById(UUID bidId) {
        return jpaRepository.findById(bidId);
    }

    @Override
    public List<Bid> findAllByBidIds(Collection<UUID> bidIds) {
        return jpaRepository.findAllById(bidIds);
    }

    @Override
    public Optional<Bid> findActiveByAuctionId(UUID auctionId) {
        return jpaRepository.findTopByAuctionIdAndStatus(auctionId, BidStatus.ACTIVE);
    }

    @Override
    public Optional<Bid> findWinner(UUID auctionId) {
        return jpaRepository.findFirstByAuctionAuctionIdAndStatusInOrderByBidPriceDesc(
                auctionId,
                List.of(BidStatus.ACTIVE, BidStatus.INHERITED));
    }

    @Override
    public Optional<Bid> findWonBid(UUID auctionId, UUID bidderId) {
        return jpaRepository.findFirstByAuctionAuctionIdAndBidderIdAndStatusInOrderByBidPriceDesc(
                auctionId,
                bidderId,
                List.of(BidStatus.ACTIVE, BidStatus.INHERITED, BidStatus.FORFEITED, BidStatus.LAPSED));
    }

    @Override
    public Optional<Bid> findSecondBid(UUID auctionId, UUID excludedBidderId) {
        return jpaRepository.findFirstByAuctionAuctionIdAndBidderIdNotAndStatusOrderByBidPriceDesc(
                auctionId,
                excludedBidderId,
                BidStatus.OUTBID);
    }

    @Override
    public boolean existsPendingBid(UUID auctionId) {
        return jpaRepository.existsByAuctionAuctionIdAndStatus(auctionId, BidStatus.PENDING);
    }

    @Override
    public boolean existsPendingBid(UUID auctionId, UUID bidderId) {
        return jpaRepository.existsByAuctionAuctionIdAndBidderIdAndStatus(auctionId,
                                                                          bidderId,
                                                                          BidStatus.PENDING);
    }

    @Override
    public Page<Bid> findAllByAuctionId(UUID auctionId, Pageable pageable) {
        return jpaRepository.findAllByAuctionId(auctionId, pageable);
    }

    @Override
    public Map<BidStatus, Long> countByStatusForAuction(UUID auctionId) {
        return jpaRepository.countGroupByStatusForAuction(auctionId)
                .stream()
                .collect(Collectors.toMap(
                        row -> (BidStatus) row[0],
                        row -> (Long) row[1]
                ));
    }
}
