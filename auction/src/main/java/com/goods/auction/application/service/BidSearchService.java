package com.goods.auction.application.service;

import com.goods.auction.domain.entity.Bid;
import com.goods.auction.domain.enumtype.BidStatus;
import com.goods.auction.domain.repository.BidRepository;
import java.util.Map;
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
public class BidSearchService {

    private static final int MAX_PAGE_SIZE = 30;

    private final BidRepository bidRepository;

    public Page<Bid> searchByAuction(UUID auctionId, int page, int size) {
        int normalizedPage = Math.max(page, 0);
        int normalizedSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        PageRequest pageRequest = PageRequest.of(
                normalizedPage,
                normalizedSize,
                Sort.by(Sort.Direction.DESC, "bidPrice").and(Sort.by(Sort.Direction.DESC, "createdAt"))
        );

        return bidRepository.findAllByAuctionId(auctionId, pageRequest);
    }

    public Map<BidStatus, Long> statsBy(UUID auctionId) {
        return bidRepository.countByStatusForAuction(auctionId);
    }
}
