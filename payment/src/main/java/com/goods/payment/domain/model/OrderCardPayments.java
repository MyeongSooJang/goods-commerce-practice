package com.goods.payment.domain.model;

import com.goods.payment.common.exception.InvalidOrderPaymentRequestException;
import com.goods.payment.domain.entity.CardTransaction;
import com.goods.payment.domain.entity.PaymentRefund;
import com.goods.payment.domain.entity.PaymentRefundItem;
import com.goods.payment.domain.enumtype.PaymentRefundMethod;
import com.goods.payment.domain.service.IdentifierGenerator;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public class OrderCardPayments {

    private final List<CardTransaction> payments;
    private final List<CardTransaction> cancels;

    public OrderCardPayments(List<CardTransaction> payments,
                             List<CardTransaction> cancels)
    {
        this.payments = List.copyOf(payments);
        this.cancels = List.copyOf(cancels);
    }

    public boolean isPaidByCard(UUID orderItemId) {
        return findPayment(orderItemId).isPresent();
    }

    public PaymentRefundMethod resolveRefundMethod(List<PaymentRefundItem> refundItems) {
        int cardRefundItemCount = findCardRefundItems(refundItems).size();
        if (cardRefundItemCount == 0) {
            return PaymentRefundMethod.WALLET;
        }
        if (cardRefundItemCount == refundItems.size()) {
            return PaymentRefundMethod.CARD;
        }
        throw new InvalidOrderPaymentRequestException("카드와 지갑이 섞인 환불은 지원하지 않습니다.");
    }

    public Money sumCardRefundAmount(List<PaymentRefundItem> refundItems) {
        return findCardRefundItems(refundItems).stream()
                .map(PaymentRefundItem::getRefundAmount)
                .reduce(Money.ZERO, Money::plus);
    }

    public Money sumCanceledAmount() {
        return cancels.stream()
                .map(CardTransaction::findPaidAmount)
                .reduce(Money.ZERO, Money::plus);
    }

    public boolean isCanceledAtPgButUnrecorded(List<PaymentRefundItem> refundItems,
                                               TossPayment tossPayment)
    {
        Money cardRefundAmount = sumCardRefundAmount(refundItems);
        Money recordedAmount = sumCanceledAmount();
        Money pgCanceledAmount = new Money(tossPayment.findCanceledAmount());
        if (!cardRefundAmount.isPositive() || !pgCanceledAmount.isEnough(recordedAmount)) {
            return false;
        }
        return pgCanceledAmount.minus(recordedAmount).isEnough(cardRefundAmount);
    }

    public String findPaymentKey() {
        if (payments.isEmpty()) {
            throw new InvalidOrderPaymentRequestException("원본 카드 결제 내역이 필요합니다.");
        }
        String paymentKey = payments.get(0).getPgPaymentKey();
        if (paymentKey == null || paymentKey.isBlank()) {
            throw new InvalidOrderPaymentRequestException("원본 카드 결제의 paymentKey가 없습니다.");
        }
        for (CardTransaction payment : payments) {
            if (!Objects.equals(paymentKey, payment.getPgPaymentKey())) {
                throw new InvalidOrderPaymentRequestException("환불 요청에 서로 다른 paymentKey가 포함되어 있습니다.");
            }
        }
        return paymentKey;
    }

    public void validateCancelable(List<PaymentRefundItem> refundItems,
                                   UUID buyerMemberId)
    {
        for (PaymentRefundItem cardRefundItem : refundItems) {
            CardTransaction payment = findPaymentOrThrow(cardRefundItem.getOrderItemId());
            if (!payment.isBuyer(buyerMemberId)) {
                throw new InvalidOrderPaymentRequestException("원본 카드 결제의 구매자 회원 ID가 요청과 일치하지 않습니다.");
            }
            validateRefundAmountWithinRemaining(payment, cardRefundItem);
        }
        findPaymentKey();
    }

    public List<CardTransaction> cancel(PaymentRefund refund,
                                        List<PaymentRefundItem> refundItems,
                                        long canceledAmount,
                                        UUID cancelTransactionGroupId,
                                        IdentifierGenerator identifierGenerator,
                                        LocalDateTime canceledAt)
    {
        validateCancelable(refundItems, refund.getBuyerMemberId());
        if (!sumCardRefundAmount(refundItems).equals(new Money(canceledAmount))) {
            throw new InvalidOrderPaymentRequestException("카드 취소 금액이 요청 금액과 일치하지 않습니다.");
        }

        return refundItems.stream()
                .map(cardRefundItem -> cancelPayment(refund,
                                                     cardRefundItem,
                                                     cancelTransactionGroupId,
                                                     identifierGenerator,
                                                     canceledAt))
                .toList();
    }

    private CardTransaction cancelPayment(PaymentRefund refund,
                                          PaymentRefundItem cardRefundItem,
                                          UUID cancelTransactionGroupId,
                                          IdentifierGenerator identifierGenerator,
                                          LocalDateTime canceledAt)
    {
        CardTransaction payment = findPaymentOrThrow(cardRefundItem.getOrderItemId());
        return payment.createApprovedCancel(identifierGenerator.generateUuid(),
                                            cancelTransactionGroupId,
                                            refund.findCardCancelScope(),
                                            cardRefundItem.getRefundAmount(),
                                            refund.getRefundReason(),
                                            canceledAt);
    }

    private void validateRefundAmountWithinRemaining(CardTransaction payment,
                                                     PaymentRefundItem cardRefundItem)
    {
        if (!findRemainingAmount(payment).isEnough(cardRefundItem.getRefundAmount())) {
            throw new InvalidOrderPaymentRequestException("카드 환불 금액이 남은 결제 금액을 초과합니다. orderItemId=" + cardRefundItem.getOrderItemId());
        }
    }

    private Money findRemainingAmount(CardTransaction payment) {
        Money canceledAmount = cancels.stream()
                .filter(cancel -> payment.getId().equals(cancel.getRelatedTransactionId()))
                .map(CardTransaction::findPaidAmount)
                .reduce(Money.ZERO, Money::plus);
        Money paidAmount = payment.findPaidAmount();
        if (!paidAmount.isEnough(canceledAmount)) {
            throw new InvalidOrderPaymentRequestException("남은 카드 결제 금액이 올바르지 않습니다. orderItemId=" + payment.getReferenceId());
        }
        return paidAmount.minus(canceledAmount);
    }

    private List<PaymentRefundItem> findCardRefundItems(List<PaymentRefundItem> refundItems) {
        return refundItems.stream()
                .filter(refundItem -> isPaidByCard(refundItem.getOrderItemId()))
                .toList();
    }

    private CardTransaction findPaymentOrThrow(UUID orderItemId) {
        return findPayment(orderItemId)
                .orElseThrow(() -> new InvalidOrderPaymentRequestException("원본 카드 결제 내역을 찾을 수 없습니다. orderItemId=" + orderItemId));
    }

    private Optional<CardTransaction> findPayment(UUID orderItemId) {
        return payments.stream()
                .filter(payment -> payment.getReferenceId().equals(orderItemId))
                .findFirst();
    }
}
