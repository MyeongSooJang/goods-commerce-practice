package com.goods.product.infrastructure.config;

import com.goods.product.infrastructure.messaging.kafka.KafkaTopics;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {

    @Bean
    public NewTopic auctionWonProductDlqTopic(
            @Value("${kafka.topic.auction-won-product-dlq.partitions:8}") int partitions
    ) {
        return TopicBuilder.name(KafkaTopics.AUCTION_WON_DLQ)
                .partitions(partitions)
                .replicas(1)
                .build();
    }
}
