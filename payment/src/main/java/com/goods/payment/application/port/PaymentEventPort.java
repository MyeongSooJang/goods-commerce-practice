package com.goods.payment.application.port;

import com.goods.payment.application.dto.OrderPaymentFailureCode;
import com.goods.payment.application.dto.SettlementDepositCommand;
import com.goods.payment.domain.entity.Escrow;
import com.goods.payment.domain.entity.PaymentRefund;
import com.goods.payment.domain.entity.PaymentRefundItem;
import com.goods.payment.domain.enumtype.ConfirmationType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * payment가 다른 서비스에 알리는 메시지 목록이다.
 * 토픽, 메시지 형식, outbox에 저장할지는 구현체가 정한다.
 */
public interface PaymentEventPort {

    /** order에 주문 결제 성공을 알린다. 호출한 트랜잭션(없으면 새 트랜잭션)에서 outbox로 저장된다. */
    void announceOrderPaymentSucceeded(UUID orderId, UUID buyerMemberId, long amount);

    /** order에 주문 결제 실패와 사유를 알린다. 호출한 트랜잭션(없으면 새 트랜잭션)에서 outbox로 저장된다. */
    void announceOrderPaymentFailed(UUID orderId, UUID buyerMemberId, long amount, OrderPaymentFailureCode reason);

    /** order에 끝난 환불의 성공·실패를 알린다. 호출한 트랜잭션에서 outbox로 저장된다. */
    void announceOrderRefundResult(PaymentRefund paymentRefund, List<PaymentRefundItem> refundItems);

    /** settlement에 해제된 escrow를 정산 후보로 알린다. 호출한 트랜잭션에서 outbox로 저장된다. */
    void announceSettlementCandidateCreated(Escrow escrow, ConfirmationType confirmationType, LocalDateTime occurredAt);

    /** 판매자에게 알릴 정산 지급 결과를 알린다. 호출한 트랜잭션에서 outbox로 저장된다. */
    void announceSettlementPayoutSucceeded(SettlementDepositCommand command, LocalDateTime processedAt);
}
