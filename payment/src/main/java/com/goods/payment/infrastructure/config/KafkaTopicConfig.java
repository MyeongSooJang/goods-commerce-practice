package com.goods.payment.infrastructure.config;

import com.goods.payment.infrastructure.messaging.kafka.KafkaTopics;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {

    @Bean
    public NewTopic paymentBidFeeChargeSucceededTopic(
            @Value("${kafka.topic.payment-bid-fee-charge-succeeded.partitions:8}") int partitions
    ) {
        return TopicBuilder.name(KafkaTopics.AUCTION_BID_FEE_CHARGE_SUCCEEDED)
                .partitions(partitions)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic paymentBidFeeChargeFailedTopic(
            @Value("${kafka.topic.payment-bid-fee-charge-failed.partitions:8}") int partitions
    ) {
        return TopicBuilder.name(KafkaTopics.AUCTION_BID_FEE_CHARGE_FAILED)
                .partitions(partitions)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic memberCreatedDlqTopic(
            @Value("${kafka.topic.member-created-dlq.partitions:8}") int partitions
    ) {
        return TopicBuilder.name(KafkaTopics.MEMBER_CREATED_DLQ)
                .partitions(partitions)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic orderPurchaseConfirmedDlqTopic(
            @Value("${kafka.topic.order-purchase-confirmed-dlq.partitions:8}") int partitions
    ) {
        return TopicBuilder.name(KafkaTopics.ORDER_PURCHASE_CONFIRMED_DLQ)
                .partitions(partitions)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic auctionBidFeeChargeRequestedDlqTopic(
            @Value("${kafka.topic.auction-bid-fee-charge-requested-dlq.partitions:8}") int partitions
    ) {
        return TopicBuilder.name(KafkaTopics.AUCTION_BID_FEE_CHARGE_REQUESTED_DLQ)
                .partitions(partitions)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic auctionBidFeeRefundRequestedDlqTopic(
            @Value("${kafka.topic.auction-bid-fee-refund-requested-dlq.partitions:8}") int partitions
    ) {
        return TopicBuilder.name(KafkaTopics.AUCTION_BID_FEE_REFUND_REQUESTED_DLQ)
                .partitions(partitions)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic auctionBidFeeForfeitRequestedDlqTopic(
            @Value("${kafka.topic.auction-bid-fee-forfeit-requested-dlq.partitions:8}") int partitions
    ) {
        return TopicBuilder.name(KafkaTopics.AUCTION_BID_FEE_FORFEIT_REQUESTED_DLQ)
                .partitions(partitions)
                .replicas(1)
                .build();
    }
}
