package com.goods.auction.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;

import com.goods.auction.domain.entity.Auction;
import com.goods.auction.domain.enumtype.AuctionStatus;
import com.goods.auction.domain.model.Money;
import com.goods.auction.domain.repository.AuctionRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AuctionSchedulerServiceTest {

    @Mock
    AuctionRepository auctionRepository;
    @Mock
    AuctionCloseService auctionCloseService;
    @Mock
    AuctionWinnerChangeService auctionWinnerChangeService;
    @Mock
    AuctionPaymentReminderService auctionPaymentReminderService;

    @InjectMocks
    AuctionSchedulerService auctionSchedulerService;

    private Auction waitingAuction;

    @BeforeEach
    void setUp() {
        LocalDateTime now = LocalDateTime.now();

        waitingAuction = Auction.create(UUID.randomUUID(),
                                        "테스트 상품",
                                        "test/thumbnail.jpg",
                                        UUID.randomUUID(),
                                        new Money(10_000),
                                        new Money(1_000),
                                        now.minusHours(1),
                                        now.plusHours(1));
    }

    @Test
    void WAITING_경매_시작_시간이_지나면_ONGOING으로_전이() {
        given(auctionRepository.findStartable(any())).willReturn(List.of(waitingAuction));

        auctionSchedulerService.startWaitingAuctions();

        assertThat(waitingAuction.getStatus()).isEqualTo(AuctionStatus.ONGOING);
    }

    @Test
    void 한_경매의_마감이_실패해도_다른_경매는_마감한다() {
        UUID failingAuctionId = UUID.randomUUID();
        UUID nextAuctionId = UUID.randomUUID();
        given(auctionRepository.findEndableIds(any())).willReturn(List.of(failingAuctionId, nextAuctionId));
        willThrow(new IllegalStateException("마감 실패")).given(auctionCloseService).close(eq(failingAuctionId), any());

        auctionSchedulerService.endExpiredAuctions();

        then(auctionCloseService).should().close(eq(nextAuctionId), any());
    }

    @Test
    void 한_경매의_만료가_실패해도_다른_경매는_만료_처리한다() {
        UUID failingAuctionId = UUID.randomUUID();
        UUID nextAuctionId = UUID.randomUUID();
        given(auctionRepository.findPaymentExpiredIds(any())).willReturn(List.of(failingAuctionId, nextAuctionId));
        willThrow(new IllegalStateException("만료 실패")).given(auctionWinnerChangeService).expire(eq(failingAuctionId), any());

        auctionSchedulerService.expireUnpaidWins();

        then(auctionWinnerChangeService).should().expire(eq(nextAuctionId), any());
    }

    @Test
    void 결제_기한이_다가온_경매마다_알림을_처리한다() {
        UUID auctionId = UUID.randomUUID();
        given(auctionRepository.findPaymentReminderIds(any())).willReturn(List.of(auctionId));

        auctionSchedulerService.remindPayments();

        then(auctionPaymentReminderService).should().remind(eq(auctionId), any());
    }
}
