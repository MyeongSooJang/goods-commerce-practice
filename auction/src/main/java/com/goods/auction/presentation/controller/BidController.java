package com.goods.auction.presentation.controller;

import com.goods.auction.application.service.BidCreateService;
import com.goods.auction.application.service.BidSearchService;
import com.goods.auction.domain.entity.Bid;
import com.goods.auction.domain.enumtype.BidStatus;
import com.goods.auction.presentation.dto.request.BidPlaceRequest;
import com.goods.auction.presentation.dto.response.ApiResponse;
import com.goods.auction.presentation.dto.response.BidResponse;
import com.goods.auction.presentation.dto.response.PagedResponse;
import com.goods.common.security.auth.annotation.CurrentMember;
import com.goods.common.security.auth.dto.AuthenticatedMember;
import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auctions/{auctionId}/bids")
@RequiredArgsConstructor
public class BidController {

    private final BidCreateService bidCreateService;
    private final BidSearchService bidSearchService;

    @PostMapping
    public ResponseEntity<ApiResponse<BidResponse>> place(
            @PathVariable UUID auctionId,
            @CurrentMember AuthenticatedMember member,
            @Valid @RequestBody BidPlaceRequest request
    ) {
        Bid bid = bidCreateService.place(auctionId, member.memberId(), request.bidPrice());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(BidResponse.from(bid)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PagedResponse<BidResponse>>> search(
            @PathVariable UUID auctionId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Page<Bid> bids = bidSearchService.searchByAuction(auctionId, page, size);
        return ResponseEntity.ok(ApiResponse.success(PagedResponse.convertPage(bids, BidResponse::from)));
    }

    @GetMapping("/stats")
    public ResponseEntity<ApiResponse<Map<BidStatus, Long>>> stats(@PathVariable UUID auctionId) {
        return ResponseEntity.ok(ApiResponse.success(bidSearchService.statsBy(auctionId)));
    }
}
