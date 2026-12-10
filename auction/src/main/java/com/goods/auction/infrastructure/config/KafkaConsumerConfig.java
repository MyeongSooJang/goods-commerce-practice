package com.goods.auction.infrastructure.config;

import com.goods.auction.infrastructure.messaging.kafka.KafkaConsumerGroups;
import com.goods.common.messaging.kafka.KafkaConsumerProps;
import java.util.Map;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;

@Configuration
public class KafkaConsumerConfig {

    @Bean
    public ConsumerFactory<String, String> consumerFactory(
            @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers
    ) {
        return new DefaultKafkaConsumerFactory<>(
                KafkaConsumerProps.defaults(bootstrapServers, KafkaConsumerGroups.AUCTION_SERVICE)
        );
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, String> kafkaListenerContainerFactory(
            ConsumerFactory<String, String> consumerFactory
    ) {
        ConcurrentKafkaListenerContainerFactory<String, String> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory);
        return factory;
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, String> bidFeeChargeResultKafkaListenerContainerFactory(
            ConsumerFactory<String, String> consumerFactory,
            @Value("${kafka.consumer.bid-fee-charge-result.concurrency:8}") int concurrency
    ) {
        ConcurrentKafkaListenerContainerFactory<String, String> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory);
        factory.setConcurrency(concurrency);
        return factory;
    }

    /**
     * 결제 성공 결과를 묶음으로 받는 전용 ConsumerFactory. 한 번에 최대 max-batch-size건을 가져온다.
     */
    @Bean
    public ConsumerFactory<String, String> bidFeeChargeCompletedBatchConsumerFactory(
            @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers,
            @Value("${kafka.consumer.bid-fee-charge-completed.max-batch-size:500}") int maxBatchSize
    ) {
        Map<String, Object> props = KafkaConsumerProps.defaults(bootstrapServers, KafkaConsumerGroups.AUCTION_SERVICE);
        props.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, maxBatchSize);
        return new DefaultKafkaConsumerFactory<>(props);
    }

    /**
     * 결제 성공 결과 배치 리스너용. 결제 실패 결과는 bidFeeChargeResultKafkaListenerContainerFactory로 건별 처리한다.
     */
    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, String> bidFeeChargeCompletedBatchKafkaListenerContainerFactory(
            ConsumerFactory<String, String> bidFeeChargeCompletedBatchConsumerFactory,
            @Value("${kafka.consumer.bid-fee-charge-result.concurrency:8}") int concurrency
    ) {
        ConcurrentKafkaListenerContainerFactory<String, String> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(bidFeeChargeCompletedBatchConsumerFactory);
        factory.setConcurrency(concurrency);
        factory.setBatchListener(true);
        return factory;
    }
}
