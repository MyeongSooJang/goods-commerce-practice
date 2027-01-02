package com.goods.order.application.port;

import com.goods.order.domain.entity.Order;
import com.goods.order.domain.entity.OrderItem;
import com.goods.order.domain.entity.ReturnRequest;
import com.goods.order.domain.enumtype.PurchaseConfirmationType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * order가 다른 서비스에 알리는 메시지 목록이다.
 * 토픽, 메시지 형식, outbox 저장 방식은 구현체가 정한다. 저장에 실패하면 announceLostWinPaymentRefunded만 예외를 던지고, 나머지는 로그만 남긴다.
 */
public interface OrderEventPort {

    /** 주문 확정(결제 완료)을 알린다. 호출한 트랜잭션에서 outbox로 저장된다. */
    void announceOrderConfirmed(Order order, Instant paidAt);

    void announceLostWinPaymentRefunded(Order order, Instant paidAt);

    /** 결제 실패를 알린다. 호출한 트랜잭션이 롤백돼도 남도록 별도 트랜잭션에서 outbox로 저장된다. */
    void announcePaymentFailed(Order order);

    /** 주문 안의 상품이 모두 확정되거나 취소된 판매자 한 명에게 구매 확정을 알린다. 호출한 트랜잭션에서 outbox로 저장된다. */
    void announcePurchaseConfirmed(Order order, UUID sellerId, PurchaseConfirmationType confirmationType);

    /** 취소되거나 반품된 주문 상품(재고 복원 대상)을 알린다. 호출한 트랜잭션에서 outbox로 저장된다. */
    void announceOrderCanceled(Order order, List<OrderItem> canceledItems, Instant canceledAt);

    /** 반품 신청을 알린다. 호출한 트랜잭션에서 outbox로 저장된다. */
    void announceReturnRequested(Order order, List<OrderItem> returnItems);

    /** 반품 완료(환불 끝)를 알린다. 호출한 트랜잭션에서 outbox로 저장된다. */
    void announceReturnCompleted(Order order, ReturnRequest returnRequest, OrderItem orderItem, BigDecimal refundedAmount);
}
