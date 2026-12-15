package com.goods.payment.domain.model;

import com.goods.payment.common.exception.EscrowNotFoundException;
import com.goods.payment.common.exception.InvalidOrderPaymentRequestException;
import com.goods.payment.domain.entity.Escrow;
import com.goods.payment.domain.enumtype.EscrowStatus;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * 한 주문의 에스크로 묶음이다. 저장하지 않고, 여러 에스크로를 함께 봐야 하는 판단(풀기, 환불 검증)을 맡는다.
 */
public class OrderEscrows {

    private final List<Escrow> escrows;

    public OrderEscrows(List<Escrow> escrows) {
        this.escrows = List.copyOf(escrows);
    }

    /**
     * 보관 중인 에스크로만 풀고, 새로 푼 에스크로를 돌려준다. 이미 풀렸거나 환불된 것은 건너뛴다.
     * 에스크로가 하나도 없으면 풀 대상이 없으므로 거절한다.
     */
    public List<Escrow> release(LocalDateTime now) {
        if (escrows.isEmpty()) {
            throw new EscrowNotFoundException();
        }
        List<Escrow> releasedEscrows = escrows.stream()
                .filter(Escrow::isHeld)
                .toList();
        releasedEscrows.forEach(escrow -> escrow.release(now));
        return releasedEscrows;
    }

    /**
     * 풀린 에스크로의 남은 금액 합계다. 이미 풀려 있던 것도 포함한다.
     */
    public Money findReleasedAmount() {
        return escrows.stream()
                .filter(Escrow::isReleased)
                .map(Escrow::getAmount)
                .reduce(Money.ZERO, Money::plus);
    }

    public EscrowStatus findReleaseStatus() {
        return findReleasedAmount().isPositive() ? EscrowStatus.RELEASED : EscrowStatus.REFUNDED;
    }

    /**
     * 판매자 반품 요청의 주문 항목이 모두 그 주문·판매자의 보관 중인 에스크로인지 확인하고, 항목별 환불 금액(남은 금액 전체)을 돌려준다.
     */
    public Map<UUID, Money> findSellerRefundAmounts(UUID orderId, UUID sellerMemberId, List<UUID> orderItemIds) {
        Map<UUID, Money> refundAmountByOrderItemId = new LinkedHashMap<>();
        for (UUID orderItemId : orderItemIds) {
            Escrow escrow = findEscrow(orderItemId)
                    .orElseThrow(() -> new InvalidOrderPaymentRequestException("주문 항목에 대한 에스크로를 찾을 수 없습니다. orderItemId=" + orderItemId));
            if (!escrow.getOrderId().equals(orderId)) {
                throw new InvalidOrderPaymentRequestException("주문 항목의 에스크로와 주문 ID가 일치하지 않습니다. orderItemId=" + orderItemId);
            }
            if (!escrow.getSellerMemberId().equals(sellerMemberId)) {
                throw new InvalidOrderPaymentRequestException("해당 주문 항목에 대한 판매자 권한이 없습니다. orderItemId=" + orderItemId);
            }
            if (!escrow.isHeld()) {
                throw new InvalidOrderPaymentRequestException("판매자 환불은 구매 확정 전 상태에서만 가능합니다.");
            }
            refundAmountByOrderItemId.put(orderItemId, escrow.getAmount());
        }
        return refundAmountByOrderItemId;
    }

    /**
     * 주문 항목별로 환불하고, 환불된 에스크로를 돌려준다. 하나라도 환불할 수 없으면 아무것도 바꾸지 않고 거절한다.
     */
    public List<Escrow> refund(UUID orderId, Map<UUID, Money> refundAmountByOrderItemId, LocalDateTime now) {
        validateRefundable(orderId, refundAmountByOrderItemId);

        List<Escrow> refundedEscrows = new ArrayList<>();
        for (Map.Entry<UUID, Money> refundEntry : refundAmountByOrderItemId.entrySet()) {
            Escrow heldEscrow = findHeldEscrow(refundEntry.getKey());
            heldEscrow.refund(refundEntry.getValue(), now);
            refundedEscrows.add(heldEscrow);
        }
        return refundedEscrows;
    }

    /**
     * 환불할 수 있는지 확인한다. 아무것도 바꾸지 않는다.
     */
    public void validateRefundable(UUID orderId, Map<UUID, Money> refundAmountByOrderItemId) {
        List<Escrow> heldEscrows = escrows.stream()
                .filter(Escrow::isHeld)
                .toList();
        if (heldEscrows.isEmpty()) {
            throw new InvalidOrderPaymentRequestException("환불할 보관 상태 에스크로를 찾을 수 없습니다.");
        }
        for (Escrow heldEscrow : heldEscrows) {
            if (!heldEscrow.getOrderId().equals(orderId)) {
                throw new InvalidOrderPaymentRequestException("에스크로의 주문 ID가 요청과 일치하지 않습니다.");
            }
        }
        for (Map.Entry<UUID, Money> refundEntry : refundAmountByOrderItemId.entrySet()) {
            findHeldEscrow(refundEntry.getKey()).validateRefundable(refundEntry.getValue());
        }
    }

    private Escrow findHeldEscrow(UUID orderItemId) {
        return findEscrow(orderItemId)
                .filter(Escrow::isHeld)
                .orElseThrow(() -> new InvalidOrderPaymentRequestException("주문 항목에 대한 보관 상태 에스크로를 찾을 수 없습니다. orderItemId=" + orderItemId));
    }

    private Optional<Escrow> findEscrow(UUID orderItemId) {
        return escrows.stream()
                .filter(escrow -> escrow.getOrderItemId().equals(orderItemId))
                .findFirst();
    }
}
