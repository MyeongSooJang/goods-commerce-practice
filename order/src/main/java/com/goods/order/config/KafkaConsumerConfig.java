package com.goods.order.config;

import com.goods.order.common.exception.CustomException;
import com.goods.order.infrastructure.kafka.KafkaConsumerGroups;
import com.goods.order.infrastructure.kafka.KafkaTopics;
import com.goods.order.infrastructure.kafka.event.AuctionWonEvent;
import com.goods.order.infrastructure.kafka.event.PaymentResultEvent;
import com.goods.common.event.contract.EventEnvelope;
import com.goods.common.messaging.kafka.DlqErrorHandlerFactory;
import com.goods.common.messaging.kafka.KafkaConsumerProps;
import java.util.Map;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.serializer.JacksonJsonDeserializer;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Configuration
public class KafkaConsumerConfig {

    @Value("${spring.kafka.bootstrap-servers}")
    private String bootstrapServers;

    @Autowired
    private JsonMapper objectMapper;

    private Map<String, Object> commonProps() {
        return KafkaConsumerProps.defaults(bootstrapServers, KafkaConsumerGroups.ORDER_GROUP);
    }

    @Bean
    public ConsumerFactory<String, EventEnvelope<PaymentResultEvent>> paymentResultConsumerFactory() {
        JacksonJsonDeserializer<EventEnvelope<PaymentResultEvent>> deserializer =
                new JacksonJsonDeserializer<>(new TypeReference<>() {}, objectMapper);
        deserializer.addTrustedPackages("*");
        deserializer.ignoreTypeHeaders();
        return new DefaultKafkaConsumerFactory<>(commonProps(), new StringDeserializer(), deserializer);
    }

    @Bean(name = "paymentListenerContainerFactory")
    public ConcurrentKafkaListenerContainerFactory<String, EventEnvelope<PaymentResultEvent>> paymentListenerContainerFactory() {
        ConcurrentKafkaListenerContainerFactory<String, EventEnvelope<PaymentResultEvent>> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(paymentResultConsumerFactory());
        return factory;
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, String> orderRefundResultListenerContainerFactory(
            KafkaTemplate<String, String> kafkaTemplate
    ) {
        return dlqListenerContainerFactory(kafkaTemplate, KafkaTopics.ORDER_REFUND_RESULT_DLQ);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, String> paidOrderCancelRequestedListenerContainerFactory(
            KafkaTemplate<String, String> kafkaTemplate
    ) {
        return dlqListenerContainerFactory(kafkaTemplate, KafkaTopics.PAID_ORDER_CANCEL_REQUESTED_DLQ);
    }

    private ConcurrentKafkaListenerContainerFactory<String, String> dlqListenerContainerFactory(
            KafkaTemplate<String, String> kafkaTemplate,
            String dlqTopic
    ) {
        ConcurrentKafkaListenerContainerFactory<String, String> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(new DefaultKafkaConsumerFactory<>(commonProps()));
        factory.setCommonErrorHandler(DlqErrorHandlerFactory.create(
                kafkaTemplate,
                dlqTopic,
                JacksonException.class,
                CustomException.class));
        return factory;
    }

    @Bean
    public ConsumerFactory<String, EventEnvelope<AuctionWonEvent>> auctionWonConsumerFactory() {
        JacksonJsonDeserializer<EventEnvelope<AuctionWonEvent>> deserializer =
                new JacksonJsonDeserializer<>(new TypeReference<>() {}, objectMapper);
        deserializer.addTrustedPackages("*");
        deserializer.ignoreTypeHeaders();
        return new DefaultKafkaConsumerFactory<>(commonProps(), new StringDeserializer(), deserializer);
    }

    @Bean(name = "auctionListenerContainerFactory")
    public ConcurrentKafkaListenerContainerFactory<String, EventEnvelope<AuctionWonEvent>> auctionListenerContainerFactory() {
        ConcurrentKafkaListenerContainerFactory<String, EventEnvelope<AuctionWonEvent>> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(auctionWonConsumerFactory());
        return factory;
    }
}
