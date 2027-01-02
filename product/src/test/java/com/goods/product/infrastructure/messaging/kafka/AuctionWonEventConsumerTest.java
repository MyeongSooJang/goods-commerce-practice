package com.goods.product.infrastructure.messaging.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import com.goods.product.domain.entity.Category;
import com.goods.product.domain.entity.Product;
import com.goods.product.domain.enumtype.ProductType;
import com.goods.product.domain.model.Money;
import com.goods.product.domain.repository.ProductRepository;
import com.goods.product.infrastructure.config.JacksonConfig;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AuctionWonEventConsumerTest {

    @Mock private ProductRepository productRepository;

    @Test
    void 소수점_자리가_붙은_낙찰가도_원_단위_가격으로_반영한다() {
        // given
        Product product = Product.create(UUID.randomUUID().toString(), "경매 상품", "설명", new Money(1_000), 1,
                Category.createRoot("잡화", "잡화", 1), ProductType.AUCTION);
        given(productRepository.findByIdWithLock(product.getProductId())).willReturn(Optional.of(product));
        AuctionWonEventConsumer consumer =
                new AuctionWonEventConsumer(productRepository, new JacksonConfig().objectMapper());

        // when
        consumer.handle("""
                {"eventType": "AUCTION_WON", "payload": {"auctionTitle": "경매 상품", "finalPrice": 100000.00,
                 "productId": "%s", "orderPrice": 90000.00}}
                """.formatted(product.getProductId()));

        // then
        assertThat(product.getPrice()).isEqualTo(new Money(100_000));
        assertThat(product.getStockQuantity()).isZero();
    }
}
