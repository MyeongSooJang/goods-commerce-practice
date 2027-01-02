package com.goods.auction.presentation.controller;

import com.goods.auction.application.dto.AuctionCreateCommand;
import com.goods.auction.application.service.AuctionCancelService;
import com.goods.auction.application.service.AuctionCreateService;
import com.goods.auction.application.service.AuctionSearchService;
import com.goods.auction.application.service.AuctionWinnerChangeService;
import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.enumtype.AuctionStatus;
import com.goods.auction.presentation.dto.response.ApiResponse;
import com.goods.auction.presentation.dto.response.AuctionResponse;
import com.goods.auction.presentation.dto.response.PagedResponse;
import com.goods.common.security.auth.annotation.CurrentMember;
import com.goods.common.security.auth.dto.AuthenticatedMember;
import jakarta.validation.Valid;
import java.time.LocalDateTime;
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
@RequestMapping("/api/auctions")
@RequiredArgsConstructor
public class AuctionController {

    private final AuctionCreateService auctionCreateService;
    private final AuctionSearchService auctionSearchService;
    private final AuctionCancelService auctionCancelService;
    private final AuctionWinnerChangeService auctionWinnerChangeService;

    @PostMapping
    public ResponseEntity<ApiResponse<AuctionResponse>> create(
            @CurrentMember AuthenticatedMember member,
            @Valid @RequestBody AuctionCreateCommand command
    ) {
        Auction auction = auctionCreateService.create(member.memberId(), command);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(AuctionResponse.from(auction)));
    }

    @PostMapping("/{auctionId}/cancel")
    public ResponseEntity<Void> cancel(@PathVariable UUID auctionId, @CurrentMember AuthenticatedMember member) {
        auctionCancelService.cancel(auctionId, member.memberId(), LocalDateTime.now());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{auctionId}/give-up")
    public ResponseEntity<Void> giveUp(@PathVariable UUID auctionId, @CurrentMember AuthenticatedMember member) {
        auctionWinnerChangeService.giveUp(auctionId, member.memberId(), LocalDateTime.now());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{auctionId:[0-9a-fA-F-]{36}}")
    public ResponseEntity<ApiResponse<AuctionResponse>> findById(@PathVariable UUID auctionId) {
        Auction auction = auctionSearchService.findById(auctionId);
        return ResponseEntity.ok(ApiResponse.success(AuctionResponse.from(auction)));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PagedResponse<AuctionResponse>>> search(
            @RequestParam(required = false) AuctionStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "9") int size
    ) {
        Page<Auction> auctions = auctionSearchService.search(status, page, size);
        return ResponseEntity.ok(ApiResponse.success(PagedResponse.convertPage(auctions, AuctionResponse::from)));
    }
}
