package com.goods.order.infrastructure.kafka;

public final class KafkaTopics {

    public static final String PAYMENT_RESULT = "payment.card-confirm-result";
    public static final String ORDER_REFUND_RESULT = "payment.order-refund-result";
    public static final String ORDER_REFUND_RESULT_DLQ = "payment.order-refund-result.dlq";
    public static final String ORDER_CANCELED = "order.canceled";
    public static final String ORDER_RETURN_REQUESTED = "order.return-requested";
    public static final String PAYMENT_FAILED = "order.payment-failed";
    public static final String ORDER_CONFIRMED = "order.confirmed";
    public static final String ORDER_PURCHASE_CONFIRMED = "order.purchase-confirmed";
    public static final String ORDER_RETURN_COMPLETED = "order.return-completed";
    public static final String ORDER_LOST_WIN_PAYMENT_REFUNDED = "order.lost-win-payment-refunded";
    public static final String PAID_ORDER_CANCEL_REQUESTED = "auction.paid-order.cancel.requested";
    public static final String PAID_ORDER_CANCEL_REQUESTED_DLQ = "auction.paid-order.cancel.requested.dlq";
    public static final String AUCTION_WON = "auction.won";
    public static final String AUCTION_WON_DLQ = "auction.won.order.dlq";
    public static final String AUCTION_SECOND_WON = "auction.second-won";
    public static final String AUCTION_CLOSED = "auction.closed";

    private KafkaTopics() {
    }
}
