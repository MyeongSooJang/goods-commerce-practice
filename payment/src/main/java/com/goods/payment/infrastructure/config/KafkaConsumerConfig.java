package com.goods.payment.infrastructure.config;

import com.goods.payment.common.exception.AuctionBidFeeEventValidationException;
import com.goods.payment.infrastructure.messaging.kafka.KafkaConsumerGroups;
import com.goods.payment.infrastructure.messaging.kafka.KafkaTopics;
import com.goods.common.messaging.kafka.DlqErrorHandlerFactory;
import com.goods.payment.common.exception.InvalidChargeRequestException;
import com.goods.payment.common.exception.InvalidOrderPaymentRequestException;
import com.goods.common.messaging.kafka.KafkaConsumerProps;
import com.goods.payment.infrastructure.messaging.kafka.contract.MemberCreatedMessage;
import com.goods.payment.infrastructure.messaging.kafka.contract.OrderPurchaseConfirmedMessage;
import java.util.Map;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import tools.jackson.core.JacksonException;
import lombok.extern.slf4j.Slf4j;

/**
 * payment 모듈 Kafka consumer(소비기) 설정을 담당한다.
 * <p>
 * 역할:
 * 1. 이벤트 타입별 ConsumerFactory를 만든다.
 * 2. @KafkaListener가 사용할 ListenerContainerFactory를 만든다.
 * 3. 특정 이벤트에 대해 재시도, 백오프, DLQ 같은 실패 처리 정책을 설정한다.
 */
@Slf4j
@Configuration
public class KafkaConsumerConfig {

    /**
     * 회원 생성 이벤트를 소비하기 위한 ConsumerFactory
     * <p>
     * 여기서 bootstrap server, consumer group, deserializer 같은
     * 공통 소비 설정이 들어간다.
     */
    @Bean
    public ConsumerFactory<String, MemberCreatedMessage> memberCreatedConsumerFactory(
            // Kafka broker 주소
            @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers
    ) {
        return createConsumerFactory(bootstrapServers, KafkaConsumerGroups.PAYMENT_SERVICE, MemberCreatedMessage.class);
    }

    /**
     * 회원 생성 이벤트를 처리할 KafkaListenerContainerFactory
     * <p>
     * 실제 @KafkaListener에서 containerFactory 이름으로 참조해서 사용한다.
     */
    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, MemberCreatedMessage>
        memberCreatedKafkaListenerContainerFactory(
            ConsumerFactory<String, MemberCreatedMessage> memberCreatedConsumerFactory,
            KafkaTemplate<String, String> kafkaTemplate
    ) {
        // ConcurrentKafkaListenerContainerFactory는 @KafkaListener 실행 환경을 만드는 공장
        ConcurrentKafkaListenerContainerFactory<String, MemberCreatedMessage> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        // 어떤 ConsumerFactory를 사용해서 Consumer를 만들지 지정
        factory.setConsumerFactory(memberCreatedConsumerFactory);
        factory.setCommonErrorHandler(DlqErrorHandlerFactory.create(
                kafkaTemplate,
                KafkaTopics.MEMBER_CREATED_DLQ,
                InvalidChargeRequestException.class,
                JacksonException.class));
        return factory;
    }

    /**
     * 주문 구매 확정 이벤트용 ConsumerFactory
     */
    @Bean
    public ConsumerFactory<String, OrderPurchaseConfirmedMessage> orderPurchaseConfirmedConsumerFactory(
            @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers
    ) {
        return createConsumerFactory(bootstrapServers, KafkaConsumerGroups.PAYMENT_SERVICE, OrderPurchaseConfirmedMessage.class);
    }

    /**
     * 배송 완료 이벤트용 ConsumerFactory
     */

    /**
     * 배송 완료 이벤트를 처리할 ListenerContainerFactory
     */
    /**
     * 주문 구매 확정 이벤트를 처리할 ListenerContainerFactory
     */
    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, OrderPurchaseConfirmedMessage>
        orderPurchaseConfirmedKafkaListenerContainerFactory(
            ConsumerFactory<String, OrderPurchaseConfirmedMessage> orderPurchaseConfirmedConsumerFactory,
            KafkaTemplate<String, String> kafkaTemplate
    ) {
        ConcurrentKafkaListenerContainerFactory<String, OrderPurchaseConfirmedMessage> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(orderPurchaseConfirmedConsumerFactory);
        factory.setCommonErrorHandler(DlqErrorHandlerFactory.create(
                kafkaTemplate,
                KafkaTopics.ORDER_PURCHASE_CONFIRMED_DLQ,
                InvalidOrderPaymentRequestException.class));
        return factory;
    }

    /**
     * 경매 입찰 보증금 처리 요청 이벤트용 ConsumerFactory
     */
    @Bean
    public ConsumerFactory<String, String> auctionBidFeeChargeRequestedConsumerFactory(
            @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers,
            @Value("${kafka.consumer.auction-bid-fee.max-batch-size:500}") int maxBatchSize
    ) {
        Map<String, Object> props = KafkaConsumerProps.defaults(bootstrapServers, KafkaConsumerGroups.PAYMENT_SERVICE);
        props.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, maxBatchSize);
        return new DefaultKafkaConsumerFactory<>(props);
    }

    /**
     * 경매 입찰 보증금 처리 요청 이벤트를 처리할 ListenerContainerFactory
     */
    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, String>
        auctionBidFeeChargeRequestedKafkaListenerContainerFactory(
            ConsumerFactory<String, String> auctionBidFeeChargeRequestedConsumerFactory,
            KafkaTemplate<String, String> kafkaTemplate,
            @Value("${kafka.consumer.auction-bid-fee.concurrency:8}") int concurrency
    ) {
        ConcurrentKafkaListenerContainerFactory<String, String> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(auctionBidFeeChargeRequestedConsumerFactory);
        factory.setConcurrency(concurrency);
        factory.setBatchListener(true);
        factory.setCommonErrorHandler(DlqErrorHandlerFactory.create(
                kafkaTemplate,
                KafkaTopics.AUCTION_BID_FEE_CHARGE_REQUESTED_DLQ,
                AuctionBidFeeEventValidationException.class));
        return factory;
    }

    /**
     * 경매 입찰 예치금 환불 요청 이벤트용 ConsumerFactory
     */
    @Bean
    public ConsumerFactory<String, String> auctionBidFeeRefundRequestedConsumerFactory(
            @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers
    ) {
        return createConsumerFactory(bootstrapServers, KafkaConsumerGroups.PAYMENT_SERVICE, String.class);
    }

    /**
     * 경매 입찰 예치금 환불 요청 이벤트를 처리할 ListenerContainerFactory
     */
    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, String>
        auctionBidFeeRefundRequestedKafkaListenerContainerFactory(
            ConsumerFactory<String, String> auctionBidFeeRefundRequestedConsumerFactory,
            KafkaTemplate<String, String> kafkaTemplate
    ) {
        ConcurrentKafkaListenerContainerFactory<String, String> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(auctionBidFeeRefundRequestedConsumerFactory);
        factory.setCommonErrorHandler(DlqErrorHandlerFactory.create(
                kafkaTemplate,
                KafkaTopics.AUCTION_BID_FEE_REFUND_REQUESTED_DLQ,
                AuctionBidFeeEventValidationException.class));
        return factory;
    }

    @Bean
    public ConsumerFactory<String, String> auctionBidFeeForfeitRequestedConsumerFactory(
            @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers
    ) {
        return createConsumerFactory(bootstrapServers, KafkaConsumerGroups.PAYMENT_SERVICE, String.class);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, String>
        auctionBidFeeForfeitRequestedKafkaListenerContainerFactory(
            ConsumerFactory<String, String> auctionBidFeeForfeitRequestedConsumerFactory,
            KafkaTemplate<String, String> kafkaTemplate
    ) {
        ConcurrentKafkaListenerContainerFactory<String, String> factory =
                new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(auctionBidFeeForfeitRequestedConsumerFactory);
        factory.setCommonErrorHandler(DlqErrorHandlerFactory.create(
                kafkaTemplate,
                KafkaTopics.AUCTION_BID_FEE_FORFEIT_REQUESTED_DLQ,
                AuctionBidFeeEventValidationException.class));
        return factory;
    }


    /**
     * 공통 ConsumerFactory 생성 메서드 (common-messaging의 KafkaConsumerProps 위임).
     */
    private <T> ConsumerFactory<String, T> createConsumerFactory(
            String bootstrapServers,
            String groupId,
            Class<T> targetType
    ) {
        return new DefaultKafkaConsumerFactory<>(
                KafkaConsumerProps.defaults(bootstrapServers, groupId)
        );
    }

    private String summarizePayload(ConsumerRecord<?, ?> record) {
        Object value = record.value();
        if (value == null) {
            return "<empty>";
        }
        String normalized = value.toString().replaceAll("\\s+", " ").trim();
        return normalized.length() <= 300 ? normalized : normalized.substring(0, 300) + "...";
    }
}
