package com.goods.order.config;

import com.goods.order.infrastructure.kafka.KafkaTopics;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {

    @Bean
    public NewTopic orderRefundResultDlqTopic(
            @Value("${kafka.topic.order-refund-result-dlq.partitions:8}") int partitions
    ) {
        return TopicBuilder.name(KafkaTopics.ORDER_REFUND_RESULT_DLQ)
                .partitions(partitions)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic auctionWonOrderDlqTopic(
            @Value("${kafka.topic.auction-won-order-dlq.partitions:8}") int partitions
    ) {
        return TopicBuilder.name(KafkaTopics.AUCTION_WON_DLQ)
                .partitions(partitions)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic orderLostWinPaymentRefundedTopic(
            @Value("${kafka.topic.order-lost-win-payment-refunded.partitions:8}") int partitions
    ) {
        return TopicBuilder.name(KafkaTopics.ORDER_LOST_WIN_PAYMENT_REFUNDED)
                .partitions(partitions)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic paidOrderCancelRequestedDlqTopic(
            @Value("${kafka.topic.paid-order-cancel-requested-dlq.partitions:8}") int partitions
    ) {
        return TopicBuilder.name(KafkaTopics.PAID_ORDER_CANCEL_REQUESTED_DLQ)
                .partitions(partitions)
                .replicas(1)
                .build();
    }
}
