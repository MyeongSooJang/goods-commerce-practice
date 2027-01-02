package com.goods.product.infrastructure.messaging.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;

import com.goods.product.application.service.AuctionStockRestoreService;
import com.goods.product.domain.entity.Category;
import com.goods.product.domain.entity.Product;
import com.goods.product.domain.enumtype.ProductStatus;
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

@ExtendWith(MockitoExtension.class)
class AuctionUnsoldEventConsumerTest {

    @Mock private ProductRepository productRepository;
    private AuctionUnsoldEventConsumer consumer;

    @BeforeEach
    void setUp() {
        consumer = new AuctionUnsoldEventConsumer(new AuctionStockRestoreService(productRepository),
                                                  new JacksonConfig().objectMapper());
    }

    @Test
    void 낙찰로_품절된_상품이_유찰되면_재고_1개로_다시_판매_상태가_된다() {
        Product product = soldOutProduct(ProductType.AUCTION);

        consumer.handle(closedMessage("AUCTION_CLOSED_UNSOLD", product.getProductId()));

        assertThat(product.getStockQuantity()).isEqualTo(1);
        assertThat(product.getStatus()).isEqualTo(ProductStatus.ACTIVE);
    }

    @Test
    void 유찰_메시지가_두_번_와도_재고는_1개이다() {
        Product product = soldOutProduct(ProductType.AUCTION);
        String message = closedMessage("AUCTION_CLOSED_UNSOLD", product.getProductId());

        consumer.handle(message);
        consumer.handle(message);

        assertThat(product.getStockQuantity()).isEqualTo(1);
    }

    @Test
    void 이미_일반_상품으로_전환된_뒤_온_유찰_메시지는_재고를_바꾸지_않는다() {
        Product product = soldOutProduct(ProductType.GENERAL);

        consumer.handle(closedMessage("AUCTION_CLOSED_UNSOLD", product.getProductId()));

        assertThat(product.getStockQuantity()).isZero();
    }

    @Test
    void 낙찰로_끝난_경매의_메시지는_재고를_바꾸지_않는다() {
        consumer.handle(closedMessage("AUCTION_CLOSED_SOLD", UUID.randomUUID()));

        verifyNoInteractions(productRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"eventType\":\"AUCTION_CLOSED_UNSOLD\",\"payload\":{\"auctionTitle\":\"옛 메시지\"}}",
            "{\"eventType\":\"AUCTION_CLOSED_UNSOLD\"}",
            "읽을 수 없는 메시지"
    })
    void 상품을_알_수_없는_메시지는_건너뛴다(String message) {
        assertThatCode(() -> consumer.handle(message)).doesNotThrowAnyException();
        verifyNoInteractions(productRepository);
    }

    @Test
    void 일시적인_장애로_복원하지_못하면_다시_처리되도록_예외를_던진다() {
        UUID productId = UUID.randomUUID();
        given(productRepository.findByIdWithLock(productId)).willThrow(new IllegalStateException("DB 연결 실패"));

        assertThatThrownBy(() -> consumer.handle(closedMessage("AUCTION_CLOSED_UNSOLD", productId)))
                .isInstanceOf(IllegalStateException.class);
    }

    private Product soldOutProduct(ProductType type) {
        Product product = Product.create(UUID.randomUUID().toString(),
                                         "상품",
                                         "설명",
                                         new Money(1_000),
                                         1,
                                         Category.createRoot("잡화", "잡화", 1),
                                         type);
        product.decreaseStock(1);
        given(productRepository.findByIdWithLock(product.getProductId())).willReturn(Optional.of(product));
        lenient().when(productRepository.save(product)).thenReturn(product);
        return product;
    }

    private String closedMessage(String eventType, UUID productId) {
        return """
                {"eventId":"%s","eventType":"%s","aggregateId":"%s","payload":{"auctionTitle":"상품","productId":"%s"}}
                """.formatted(UUID.randomUUID(), eventType, UUID.randomUUID(), productId);
    }
}
