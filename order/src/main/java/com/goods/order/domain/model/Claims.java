package com.goods.order.domain.model;

import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Claim;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.entity.OrderItem;
import com.goods.order.domain.entity.ReturnRequest;
import com.goods.order.domain.enumtype.AuctionDepositHandling;
import com.goods.order.domain.enumtype.PaymentRefundType;
import com.goods.order.domain.enumtype.PickupType;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

public record Claims(List<Claim> claims) {

    public boolean isEmpty() {
        return claims.isEmpty();
    }

    public boolean hasCancel() {
        return countCancels() > 0;
    }

    public boolean hasReturn() {
        return countReturns() > 0;
    }

    public boolean hasPaymentRefund() {
        return claims.stream().anyMatch(Claim::isPaymentRefund);
    }

    public boolean hasRequestedRefund() {
        return claims.stream().anyMatch(Claim::hasRequestedRefund);
    }

    public int countCancels() {
        return (int) cancels().count();
    }

    public int countReturns() {
        return (int) returns().count();
    }

    public void validateAuctionDepositForfeit(Boolean forfeitAcknowledged) {
        if (hasCancel()
                && findOrder().hasForfeitableAuctionDeposit()
                && !Boolean.TRUE.equals(forfeitAcknowledged)) {
            throw new CustomException(ErrorCode.AUCTION_DEPOSIT_FORFEIT_NOT_ACKNOWLEDGED);
        }
    }

    public String findReturnRejectReason(OrderItem orderItem) {
        return returns()
                .filter(claim -> claim.isFor(orderItem))
                .max(Comparator.comparing(Claim::getRequestedAt))
                .filter(Claim::isRejected)
                .map(Claim::getRejectReason)
                .orElse(null);
    }

    public void startCancelRefund(UUID refundRequestId, LocalDateTime now) {
        cancels().forEach(claim -> claim.startRefund(refundRequestId, now));
    }

    public void completeRefund(LocalDateTime now) {
        claims.forEach(claim -> claim.completeRefund(now));
    }

    public void failRefund(LocalDateTime now) {
        claims.forEach(claim -> claim.failRefund(now));
    }

    public void restartPaymentRefund(UUID refundRequestId, LocalDateTime now) {
        validatePaymentRefundExists();
        paymentRefunds().forEach(claim -> claim.restartPaymentRefund(refundRequestId, now));
    }

    public List<ReturnRequest> createReturnRequests(PickupType pickupType, String returnAddress) {
        return returns()
                .map(claim -> ReturnRequest.create(claim, pickupType, returnAddress))
                .toList();
    }

    public List<OrderItem> findOrderItems() {
        return claims.stream().map(Claim::getOrderItem).toList();
    }

    public List<OrderItem> findReturnItems() {
        return returns().map(Claim::getOrderItem).toList();
    }

    public Order findOrder() {
        return claims.getFirst().getOrderItem().getOrder();
    }

    public UUID findSellerId() {
        return claims.getFirst().getSellerId();
    }

    public String findReason() {
        return claims.getFirst().getReason();
    }

    public PaymentRefundType findRefundType() {
        return findOrder().hasItemCount(claims.size()) ? PaymentRefundType.FULL : PaymentRefundType.PARTIAL;
    }

    public AuctionDepositHandling findAuctionDepositHandling() {
        if (!findOrder().isAuction()) {
            return null;
        }
        return claims.getFirst().findAuctionDepositHandling();
    }

    public UUID findDepositAuctionId() {
        if (findAuctionDepositHandling() == null) {
            return null;
        }
        return findOrder().getAuctionId();
    }

    private void validatePaymentRefundExists() {
        if (!hasPaymentRefund()) {
            throw new CustomException(ErrorCode.PAYMENT_REFUND_NOT_RETRYABLE);
        }
    }

    private Stream<Claim> paymentRefunds() {
        return claims.stream().filter(Claim::isPaymentRefund);
    }

    private Stream<Claim> cancels() {
        return claims.stream().filter(Claim::isCancel);
    }

    private Stream<Claim> returns() {
        return claims.stream().filter(Claim::isReturn);
    }
}
