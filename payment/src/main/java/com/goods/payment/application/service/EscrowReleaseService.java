package com.goods.payment.application.service;

import com.goods.payment.application.dto.EscrowReleaseCommand;
import com.goods.payment.application.dto.EscrowReleaseResult;
import com.goods.payment.domain.entity.AuctionDeposit;
import com.goods.payment.domain.entity.Escrow;
import com.goods.payment.domain.model.OrderEscrows;
import com.goods.payment.domain.repository.AuctionDepositRepository;
import com.goods.payment.domain.repository.EscrowRepository;
import com.goods.payment.domain.service.TimeProvider;
import com.goods.payment.application.port.PaymentEventPort;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@Transactional
/**
 * escrow 해제 유스케이스를 담당한다.
 * 구매확정 이후 seller별 escrow들을 RELEASED로 전환하고 정산 후보 이벤트를 발행한다.
 * 경매 주문이면 풀기 전에 구매자의 보증금을 escrow에 합친다.
 */
@RequiredArgsConstructor
public class EscrowReleaseService {

    private final EscrowRepository escrowRepository;
    private final AuctionDepositRepository auctionDepositRepository;
    private final PaymentEventPort paymentEventPort;
    private final TimeProvider timeProvider;

    /**
     * orderId와 sellerMemberId에 해당하는 escrow들을 해제하고 후속 이벤트를 발행한다.
     * 이미 RELEASED 상태면 기존 결과를 그대로 반환해 멱등하게 처리한다.
     */
    public EscrowReleaseResult releaseEscrow(EscrowReleaseCommand command) {
        // orderItem 단위 escrow로 전환되어도 구매확정 단위는 orderId + sellerMemberId를 유지한다.
        OrderEscrows sellerEscrows = new OrderEscrows(escrowRepository.findAllByOrderIdAndSellerMemberIdForUpdate(
                command.orderId(),
                command.sellerMemberId()
        ));

        LocalDateTime now = timeProvider.now();
        if (command.isAuctionPurchase()) {
            sellerEscrows.findHeldEscrow()
                    .ifPresent(escrow -> applyAuctionDeposit(escrow, command, now));
        }
        List<Escrow> releasedEscrows = sellerEscrows.release(now);
        escrowRepository.saveAll(releasedEscrows);

        // settlement는 escrow 단위 원천 항목을 적재하므로, 해제된 escrow별로 후보를 발행한다.
        for (Escrow releasedEscrow : releasedEscrows) {
            paymentEventPort.announceSettlementCandidateCreated(releasedEscrow, command.confirmationType(), now);
        }

        return new EscrowReleaseResult(
                command.orderId(),
                sellerEscrows.findReleasedAmount().amount(),
                sellerEscrows.findReleaseStatus(),
                now
        );
    }

    private void applyAuctionDeposit(Escrow escrow,
                                     EscrowReleaseCommand command,
                                     LocalDateTime now)
    {
        auctionDepositRepository.findHeldByAuctionIdForUpdate(command.auctionId())
                .filter(deposit -> deposit.isHeldBy(command.buyerMemberId()))
                .ifPresentOrElse(deposit -> applyAuctionDeposit(deposit, escrow, command, now),
                                 () -> log.info("합칠 경매 예치금 없음: orderId={}, auctionId={}, buyerId={}",
                                                command.orderId(), command.auctionId(), command.buyerMemberId()));
    }

    private void applyAuctionDeposit(AuctionDeposit deposit,
                                     Escrow escrow,
                                     EscrowReleaseCommand command,
                                     LocalDateTime now)
    {
        deposit.applyTo(escrow, command.buyerMemberId(), now);
        auctionDepositRepository.save(deposit);
    }
}
