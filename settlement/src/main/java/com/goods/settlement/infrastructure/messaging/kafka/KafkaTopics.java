package com.goods.settlement.infrastructure.messaging.kafka;

public final class KafkaTopics {

    public static final String SETTLEMENT_CANDIDATE_CREATED = "payment.settlement-candidate-created";
    public static final String SETTLEMENT_CANDIDATE_CREATED_DLQ = "payment.settlement-candidate-created.dlq";

    private KafkaTopics() {
    }
}
