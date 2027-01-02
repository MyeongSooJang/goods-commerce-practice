package com.goods.auction.domain.repository;

import com.goods.auction.domain.entity.Bid;
import com.goods.auction.domain.enumtype.BidStatus;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface BidRepository {

    Bid save(Bid bid);

    Optional<Bid> findById(UUID bidId);

    List<Bid> findAllByBidIds(Collection<UUID> bidIds);

    Optional<Bid> findActiveByAuctionId(UUID auctionId);

    Optional<Bid> findWinner(UUID auctionId);

    Optional<Bid> findWonBid(UUID auctionId, UUID bidderId);

    Optional<Bid> findSecondBid(UUID auctionId, UUID excludedBidderId);

    boolean existsPendingBid(UUID auctionId);

    boolean existsPendingBid(UUID auctionId, UUID bidderId);

    Page<Bid> findAllByAuctionId(UUID auctionId, Pageable pageable);

    Map<BidStatus, Long> countByStatusForAuction(UUID auctionId);
}
