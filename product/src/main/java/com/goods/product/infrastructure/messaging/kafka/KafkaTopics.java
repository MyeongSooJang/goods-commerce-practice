package com.goods.product.infrastructure.messaging.kafka;

public final class KafkaTopics {

    public static final String PRODUCT_CREATED = "product.created";
    public static final String PRODUCT_UPDATED = "product.updated";
    public static final String PRODUCT_DELETED = "product.deleted";
    public static final String PRODUCT_THUMBNAIL_CHANGED = "product.thumbnail-changed";
    public static final String AUCTION_WON      = "auction.won";
    public static final String AUCTION_WON_DLQ  = "auction.won.product.dlq";
    public static final String AUCTION_CLOSED   = "auction.closed";
    public static final String ORDER_CANCELED    = "order.canceled";
    public static final String ORDER_PAYMENT_FAILED = "order.payment-failed";

    private KafkaTopics() {}
}
