package com.goods.product.infrastructure.messaging.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import com.goods.product.domain.entity.Category;
import com.goods.product.domain.entity.Product;
import com.goods.product.domain.enumtype.ProductType;
import com.goods.product.domain.model.Money;
import com.goods.product.domain.repository.ProductRepository;
import com.goods.product.infrastructure.config.JacksonConfig;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.core.JacksonException;

@ExtendWith(MockitoExtension.class)
class AuctionWonEventConsumerTest {

    @Mock private ProductRepository productRepository;
    private AuctionWonEventConsumer consumer;

    @BeforeEach
    void setUp() {
        consumer = new AuctionWonEventConsumer(productRepository, new JacksonConfig().objectMapper());
    }

    @Test
    void 낙찰가를_상품_가격으로_반영하고_재고를_줄인다() {
        // given
        Product product = Product.create(UUID.randomUUID().toString(), "경매 상품", "설명", new Money(1_000), 1,
                Category.createRoot("잡화", "잡화", 1), ProductType.AUCTION);
        given(productRepository.findByIdWithLock(product.getProductId())).willReturn(Optional.of(product));

        // when
        consumer.handle(wonMessage(product.getProductId(), "100000"));

        // then
        assertThat(product.getPrice()).isEqualTo(new Money(100_000));
        assertThat(product.getStockQuantity()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"100000.5", "100000.00"})
    void 낙찰가에_소수점이_있으면_반영하지_않고_예외를_던진다(String finalPrice) {
        assertThatThrownBy(() -> consumer.handle(wonMessage(UUID.randomUUID(), finalPrice)))
                .isInstanceOf(JacksonException.class);

        verifyNoInteractions(productRepository);
    }

    private String wonMessage(UUID productId, String finalPrice) {
        return """
                {"eventType": "AUCTION_WON", "payload": {"auctionTitle": "경매 상품", "finalPrice": %s,
                 "productId": "%s", "orderPrice": 90000}}
                """.formatted(finalPrice, productId);
    }
}
