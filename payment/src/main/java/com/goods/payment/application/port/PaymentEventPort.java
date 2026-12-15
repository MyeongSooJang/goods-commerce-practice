package com.goods.payment.application.port;

import com.goods.payment.application.dto.OrderPaymentFailureCode;
import com.goods.payment.application.dto.SettlementPayoutCommand;
import com.goods.payment.domain.entity.Escrow;
import com.goods.payment.domain.entity.PaymentRefund;
import com.goods.payment.domain.enumtype.ConfirmationType;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * payment가 다른 서비스에 알리는 메시지 목록이다.
 * 토픽, 메시지 형식, outbox에 저장할지는 구현체가 정한다.
 */
public interface PaymentEventPort {

    /** order에 주문 결제 성공을 알린다. 호출한 트랜잭션(없으면 새 트랜잭션)에서 outbox로 저장된다. */
    void announceOrderPaymentSucceeded(UUID orderId, UUID buyerMemberId, BigDecimal amount);

    /** order에 주문 결제 실패와 사유를 알린다. 호출한 트랜잭션(없으면 새 트랜잭션)에서 outbox로 저장된다. */
    void announceOrderPaymentFailed(UUID orderId, UUID buyerMemberId, BigDecimal amount, OrderPaymentFailureCode reason);

    /** order에 환불 완료를 알린다. 호출한 트랜잭션에서 outbox로 저장된다. */
    void announceOrderRefundSucceeded(PaymentRefund paymentRefund, List<UUID> orderItemIds);

    /** settlement에 해제된 escrow를 정산 후보로 알린다. 호출한 트랜잭션에서 outbox로 저장된다. */
    void announceSettlementCandidateCreated(Escrow escrow, ConfirmationType confirmationType, LocalDateTime occurredAt);

    /** settlement에 정산 지급이 판매자 지갑에 반영됐음을 알린다. 호출한 트랜잭션에서 outbox로 저장된다. */
    void announceSettlementPayoutSucceeded(SettlementPayoutCommand command, LocalDateTime processedAt);

    /** settlement에 판매자 지갑이 없어 지급할 수 없음을 알린다. 호출한 트랜잭션에서 outbox로 저장된다. */
    void announceSettlementPayoutWalletNotFound(SettlementPayoutCommand command, LocalDateTime processedAt);
}
