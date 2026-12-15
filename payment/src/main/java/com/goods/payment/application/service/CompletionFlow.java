package com.goods.payment.application.service;

enum CompletionFlow {
    CANCELLATION_API(true),
    SELLER_REFUND_KAFKA(false),
    RECOVERY(false);

    private final boolean notifiesOrderByApi;

    CompletionFlow(boolean notifiesOrderByApi) {
        this.notifiesOrderByApi = notifiesOrderByApi;
    }

    boolean notifiesOrderByApi() {
        return notifiesOrderByApi;
    }
}
