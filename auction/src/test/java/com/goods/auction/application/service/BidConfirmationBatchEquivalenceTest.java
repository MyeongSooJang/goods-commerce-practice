package com.goods.auction.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import com.goods.auction.application.port.AuctionEventPort;
import com.goods.auction.application.dto.BidConfirmationResult;
import com.goods.auction.application.event.BidFailedEvent;
import com.goods.auction.application.event.BidPlacedEvent;
import com.goods.auction.application.service.fake.InMemoryAuctionRepository;
import com.goods.auction.application.service.fake.InMemoryBidRepository;
import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.entity.Bid;
import com.goods.auction.domain.enumtype.BidFailureReason;
import com.goods.auction.domain.enumtype.BidStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.ApplicationEventPublisher;

@DisplayName("묶음 확정은 건별 확정과 같은 결과를 낸다")
class BidConfirmationBatchEquivalenceTest {

    private final List<UUID> bidders = List.of(new UUID(3, 1), new UUID(3, 2), new UUID(3, 3));

    /** 입찰 하나의 명세: 누가 얼마에 입찰했는가. */
    private record BidSpec(int bidderIndex, long price) {
    }

    /** 두 방식의 결과를 순번 기준으로 비교하기 위한 요약. */
    private record Outcome(List<BidStatus> statuses, BigDecimal highestPrice, LocalDateTime endedAt,
                           List<Integer> refundedBidIndexes, List<UUID> outbidBidderIds, List<String> placedEvents,
                           List<BidFailedEvent> failedEvents) {
    }

    /** 같은 명세로 만든 독립된 세계. 입찰 ID는 세계마다 다르므로 순번으로 가리킨다. */
    private class World {
        final InMemoryBidRepository bids = new InMemoryBidRepository();
        final InMemoryAuctionRepository auctions = new InMemoryAuctionRepository();
        final List<BidPlacedEvent> placedEvents = new ArrayList<>();
        final List<BidFailedEvent> failedEvents = new ArrayList<>();
        final List<Bid> orderedBids = new ArrayList<>();
        final Auction auction;

        /** createdAt은 두 세계가 같은 경매 일정(종료 시각)을 갖도록 함께 넘기는 기준 시각이다. */
        World(LocalDateTime createdAt, Long existingActivePrice, List<BidSpec> specs) {
            auction = Auction.create(UUID.randomUUID(), "상품", "thumb.jpg", UUID.randomUUID(),
                    BigDecimal.valueOf(50_000), BigDecimal.valueOf(1_000), createdAt.minusHours(1), createdAt.plusDays(1));
            auctions.save(auction);
            if (existingActivePrice != null) {
                Bid active = Bid.place(auction, bidders.get(0), BigDecimal.valueOf(existingActivePrice));
                auction.updateHighestPrice(active.getBidPrice());
                bids.save(active);
            }
            specs.forEach(spec -> orderedBids.add(bids.save(
                    Bid.placePending(auction, bidders.get(spec.bidderIndex()), BigDecimal.valueOf(spec.price()), createdAt))));
        }

        ApplicationEventPublisher eventPublisher() {
            return event -> {
                if (event instanceof BidPlacedEvent placed) {
                    placedEvents.add(placed);
                }
                if (event instanceof BidFailedEvent failed) {
                    failedEvents.add(failed);
                }
            };
        }

        int indexOf(UUID bidId) {
            for (int i = 0; i < orderedBids.size(); i++) {
                if (orderedBids.get(i).getBidId().equals(bidId)) {
                    return i;
                }
            }
            throw new IllegalArgumentException("모르는 입찰: " + bidId);
        }

        Outcome outcome(List<Integer> refundedBidIndexes, List<UUID> outbidBidderIds) {
            List<String> placed = placedEvents.stream()
                    .map(event -> event.bidderId() + "/" + event.bidPrice().stripTrailingZeros() + "/" + event.endAt())
                    .toList();
            return new Outcome(orderedBids.stream().map(Bid::getStatus).toList(), auction.getCurrentHighestPrice(),
                    auction.getEndedAt(), refundedBidIndexes, outbidBidderIds, placed, failedEvents);
        }
    }

    /** 기존 경로: 결과 메시지 하나마다 컨슈머가 PENDING인지 보고 activate를 호출한다. */
    private Outcome confirmOneByOne(World world, List<Integer> deliveries) {
        List<UUID> outbidBidderIds = new ArrayList<>();
        List<Integer> refundedBidIndexes = new ArrayList<>();
        AuctionEventPort auctionEventPort = mock(AuctionEventPort.class);
        doAnswer(call -> outbidBidderIds.add(call.getArgument(1))).when(auctionEventPort).notifyOutbid(any(), any());
        doAnswer(call -> refundedBidIndexes.add(world.indexOf(call.getArgument(0))))
                .when(auctionEventPort).requestBidFeeRefund(any(), any(), any());
        BidUpdateService service = new BidUpdateService(world.bids, world.auctions, world.eventPublisher(),
                auctionEventPort);

        for (int index : deliveries) {
            Bid bid = world.orderedBids.get(index);
            if (bid.isPending()) {
                service.activate(bid.getBidId());
            }
        }
        return world.outcome(refundedBidIndexes, outbidBidderIds);
    }

    private Outcome confirmAsBatch(World world, List<Integer> deliveries) {
        BidConfirmationBatchService service =
                new BidConfirmationBatchService(world.bids, world.auctions, world.eventPublisher());
        List<UUID> bidIds = deliveries.stream().map(index -> world.orderedBids.get(index).getBidId()).toList();

        BidConfirmationResult result = service.confirmAll(world.auction.getAuctionId(), bidIds);

        List<Integer> refundedBidIndexes = result.refundTargets().stream()
                .map(target -> world.indexOf(target.bidId())).toList();
        return world.outcome(refundedBidIndexes, result.outbidBidderIds());
    }

    private void assertSameOutcome(Long existingActivePrice, List<BidSpec> specs, List<Integer> deliveries) {
        LocalDateTime createdAt = LocalDateTime.now();
        Outcome expected = confirmOneByOne(new World(createdAt, existingActivePrice, specs), deliveries);
        Outcome actual = confirmAsBatch(new World(createdAt, existingActivePrice, specs), deliveries);

        assertThat(actual).isEqualTo(expected);
    }

    private List<Integer> inOrder(int size) {
        List<Integer> deliveries = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            deliveries.add(i);
        }
        return deliveries;
    }

    @Test
    void 더_높은_입찰의_결과가_먼저_도착하면_낮은_입찰자에게_실패를_알린다() {
        World world = new World(LocalDateTime.now(), null, List.of(new BidSpec(0, 51_000), new BidSpec(1, 55_000)));

        Outcome outcome = confirmAsBatch(world, List.of(1, 0));

        assertThat(outcome.statuses()).containsExactly(BidStatus.CANCELED, BidStatus.ACTIVE);
        assertThat(outcome.failedEvents())
                .containsExactly(new BidFailedEvent(bidders.get(0), BidFailureReason.HIGHER_BID_EXISTS));
    }

    @Test
    @DisplayName("가격이 계속 오르는 입찰")
    void risingBids() {
        List<BidSpec> specs = List.of(new BidSpec(0, 50_000), new BidSpec(1, 51_000), new BidSpec(2, 52_000));
        assertSameOutcome(null, specs, inOrder(3));
    }

    @Test
    @DisplayName("낮거나 같은 입찰이 섞여 있다")
    void lowerAndEqualBidsMixed() {
        List<BidSpec> specs = List.of(new BidSpec(0, 52_000), new BidSpec(1, 51_000),
                new BidSpec(2, 53_000), new BidSpec(0, 53_000));
        assertSameOutcome(null, specs, inOrder(4));
    }

    @Test
    @DisplayName("묶음 시작 전에 ACTIVE 입찰이 있다")
    void existingActiveBid() {
        List<BidSpec> specs = List.of(new BidSpec(1, 54_000), new BidSpec(2, 56_000));
        assertSameOutcome(55_000L, specs, inOrder(2));
    }

    @Test
    @DisplayName("같은 결과가 중복으로 들어와도 결과가 같다")
    void duplicateDeliveries() {
        List<BidSpec> specs = List.of(new BidSpec(0, 50_000), new BidSpec(1, 52_000), new BidSpec(2, 51_000));
        assertSameOutcome(null, specs, List.of(0, 1, 1, 2, 0));
    }

    @ParameterizedTest(name = "seed={0}")
    @ValueSource(longs = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20})
    @DisplayName("무작위 입찰과 중복 결과도 건별 확정과 같다")
    void randomBids(long seed) {
        Random random = new Random(seed);
        List<BidSpec> specs = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            specs.add(new BidSpec(random.nextInt(3), 50_000L + 1_000L * random.nextInt(12)));
        }
        List<Integer> deliveries = new ArrayList<>(inOrder(30));
        for (int i = 0; i < 5; i++) {
            deliveries.add(random.nextInt(deliveries.size()), random.nextInt(30));
        }
        assertSameOutcome(random.nextBoolean() ? 52_000L : null, specs, deliveries);
    }
}
