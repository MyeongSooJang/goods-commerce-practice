package com.goods.payment.domain.model;

import com.goods.payment.common.exception.EscrowNotFoundException;
import com.goods.payment.common.exception.InvalidOrderPaymentRequestException;
import com.goods.payment.common.exception.RefundInProgressException;
import com.goods.payment.domain.entity.Escrow;
import com.goods.payment.domain.entity.PaymentRefundItem;
import com.goods.payment.domain.enumtype.EscrowStatus;
import com.goods.payment.domain.service.IdGenerator;
import com.goods.payment.domain.service.OrderPaymentValidationItemData;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * 한 주문의 에스크로 묶음이다. 저장하지 않고, 여러 에스크로를 함께 봐야 하는 판단(풀기, 환불 검증)을 맡는다.
 */
public class OrderEscrows {

    private final List<Escrow> escrows;

    public OrderEscrows(List<Escrow> escrows) {
        this.escrows = List.copyOf(escrows);
    }

    /**
     * 주문 항목마다 판매자 몫을 보관하는 에스크로를 만든다.
     */
    public static OrderEscrows hold(
            UUID orderId,
            List<OrderPaymentValidationItemData> orderItems,
            IdGenerator idGenerator,
            LocalDateTime now
    ) {
        List<Escrow> heldEscrows = orderItems.stream()
                .map(orderItem -> Escrow.hold(
                        idGenerator.generateUuid(),
                        orderId,
                        orderItem.orderItemId(),
                        orderItem.sellerId(),
                        new Money(orderItem.lineAmount()),
                        now
                ))
                .toList();
        return new OrderEscrows(heldEscrows);
    }

    public List<Escrow> findEscrows() {
        return escrows;
    }

    public Optional<Escrow> findHeldEscrow() {
        return escrows.stream()
                .filter(Escrow::isHeld)
                .findFirst();
    }

    public List<UUID> findEscrowIds() {
        return escrows.stream()
                .map(Escrow::getId)
                .toList();
    }

    public List<UUID> findOrderItemIds() {
        return escrows.stream()
                .map(Escrow::getOrderItemId)
                .toList();
    }

    /**
     * 보관 중인 에스크로만 풀고, 새로 푼 에스크로를 돌려준다. 이미 풀렸거나 환불된 것은 건너뛴다.
     * 에스크로가 하나도 없으면 풀 대상이 없으므로 거절한다.
     */
    public List<Escrow> release(LocalDateTime now) {
        if (escrows.isEmpty()) {
            throw new EscrowNotFoundException();
        }
        if (escrows.stream().anyMatch(Escrow::isProcessing)) {
            throw new IllegalStateException("환불이 처리 중인 에스크로가 있어 구매확정으로 풀 수 없습니다.");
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
     * 판매자 반품 요청의 주문 항목이 모두 그 주문·판매자의 보관 중인 에스크로인지 확인한다. 아무것도 바꾸지 않는다.
     */
    public void validateSellerRefundable(UUID orderId, UUID sellerMemberId, List<UUID> orderItemIds) {
        for (UUID orderItemId : orderItemIds) {
            Escrow escrow = findEscrowOrEmpty(orderItemId)
                    .orElseThrow(() -> new InvalidOrderPaymentRequestException("주문 항목에 대한 에스크로를 찾을 수 없습니다. orderItemId=" + orderItemId));
            if (!escrow.getOrderId().equals(orderId)) {
                throw new InvalidOrderPaymentRequestException("주문 항목의 에스크로와 주문 ID가 일치하지 않습니다. orderItemId=" + orderItemId);
            }
            if (!escrow.getSellerMemberId().equals(sellerMemberId)) {
                throw new InvalidOrderPaymentRequestException("해당 주문 항목에 대한 판매자 권한이 없습니다. orderItemId=" + orderItemId);
            }
            if (escrow.isProcessing()) {
                throw new RefundInProgressException("이미 환불이 처리 중인 주문 항목입니다. orderItemId=" + orderItemId);
            }
            if (!escrow.isHeld()) {
                throw new InvalidOrderPaymentRequestException("판매자 환불은 구매 확정 전 상태에서만 가능합니다.");
            }
        }
    }

    /**
     * 주문 항목의 에스크로에 남은 금액이다. 전액 환불하는 금액이 된다.
     */
    public Money findRefundAmount(UUID orderItemId) {
        return findEscrowOrEmpty(orderItemId)
                .orElseThrow(() -> new InvalidOrderPaymentRequestException("주문 항목에 대한 에스크로를 찾을 수 없습니다. orderItemId=" + orderItemId))
                .getAmount();
    }

    /**
     * 주문 항목별 환불을 시작해 처리 중으로 바꾸고, 시작한 에스크로를 돌려준다. 하나라도 시작할 수 없으면 아무것도 바꾸지 않고 거절한다.
     */
    public List<Escrow> startRefund(UUID orderId, List<PaymentRefundItem> refundItems) {
        validateRefundable(orderId, refundItems);

        List<Escrow> startedEscrows = new ArrayList<>();
        for (PaymentRefundItem refundItem : refundItems) {
            Escrow heldEscrow = findEscrow(refundItem.getOrderItemId(), Escrow::isHeld);
            heldEscrow.startRefund();
            startedEscrows.add(heldEscrow);
        }
        return startedEscrows;
    }

    /**
     * 처리 중인 에스크로의 환불을 되돌려 보관 상태로 돌리고, 되돌린 에스크로를 돌려준다.
     */
    public List<Escrow> cancelRefund() {
        List<Escrow> processingEscrows = escrows.stream()
                .filter(Escrow::isProcessing)
                .toList();
        processingEscrows.forEach(Escrow::cancelRefund);
        return processingEscrows;
    }

    /**
     * 주문 항목별로 환불을 끝내고, 환불된 에스크로를 돌려준다. 보관 또는 처리 중인 에스크로만 환불할 수 있고,
     * 하나라도 환불할 수 없으면 아무것도 바꾸지 않고 거절한다.
     */
    public List<Escrow> refund(UUID orderId, List<PaymentRefundItem> refundItems, LocalDateTime now) {
        validateRefundCompletable(orderId, refundItems);

        List<Escrow> refundedEscrows = new ArrayList<>();
        for (PaymentRefundItem refundItem : refundItems) {
            Escrow refundableEscrow = findEscrow(refundItem.getOrderItemId(), Escrow::isRefundCompletable);
            refundableEscrow.refund(refundItem.getRefundAmount(), now);
            refundedEscrows.add(refundableEscrow);
        }
        return refundedEscrows;
    }

    /**
     * 환불을 시작할 수 있는지 확인한다. 아무것도 바꾸지 않는다.
     */
    public void validateRefundable(UUID orderId, List<PaymentRefundItem> refundItems) {
        for (PaymentRefundItem refundItem : refundItems) {
            boolean processing = findEscrowOrEmpty(refundItem.getOrderItemId())
                    .filter(Escrow::isProcessing)
                    .isPresent();
            if (processing) {
                throw new RefundInProgressException("이미 환불이 처리 중인 주문 항목입니다. orderItemId=" + refundItem.getOrderItemId());
            }
        }
        validateRefund(orderId, refundItems, Escrow::isHeld, Escrow::validateRefundable);
    }

    private void validateRefundCompletable(UUID orderId, List<PaymentRefundItem> refundItems) {
        validateRefund(orderId, refundItems, Escrow::isRefundCompletable, Escrow::validateRefundCompletable);
    }

    private void validateRefund(
            UUID orderId,
            List<PaymentRefundItem> refundItems,
            Predicate<Escrow> refundableState,
            BiConsumer<Escrow, Money> validateAmount
    ) {
        List<Escrow> refundableEscrows = escrows.stream()
                .filter(refundableState)
                .toList();
        if (refundableEscrows.isEmpty()) {
            throw new InvalidOrderPaymentRequestException("환불할 보관 상태 에스크로를 찾을 수 없습니다.");
        }
        for (Escrow refundableEscrow : refundableEscrows) {
            if (!refundableEscrow.getOrderId().equals(orderId)) {
                throw new InvalidOrderPaymentRequestException("에스크로의 주문 ID가 요청과 일치하지 않습니다.");
            }
        }
        for (PaymentRefundItem refundItem : refundItems) {
            validateAmount.accept(findEscrow(refundItem.getOrderItemId(), refundableState), refundItem.getRefundAmount());
        }
    }

    private Escrow findEscrow(UUID orderItemId, Predicate<Escrow> state) {
        return findEscrowOrEmpty(orderItemId)
                .filter(state)
                .orElseThrow(() -> new InvalidOrderPaymentRequestException("주문 항목에 대한 보관 상태 에스크로를 찾을 수 없습니다. orderItemId=" + orderItemId));
    }

    private Optional<Escrow> findEscrowOrEmpty(UUID orderItemId) {
        return escrows.stream()
                .filter(escrow -> escrow.getOrderItemId().equals(orderItemId))
                .findFirst();
    }
}
