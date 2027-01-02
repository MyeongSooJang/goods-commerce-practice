package com.goods.ai.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.goods.ai.application.dto.ProductDraftAssistCommand;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ProductDraftAssistFallbackFactoryTest {

    private final ProductDraftAssistFallbackFactory factory = new ProductDraftAssistFallbackFactory();

    @ParameterizedTest
    @CsvSource({"'25,000', 25000", "25000.5, 0", "25000.00, 0", "가격 미정, 0"})
    void 입력한_가격이_원_단위_정수일_때만_초안_가격으로_쓴다(String priceDraft, long expected) {
        ProductDraftAssistCommand command = draftWithPrice(priceDraft);

        assertThat(factory.create(command, "안내").suggestedPrice()).isEqualTo(expected);
    }

    private ProductDraftAssistCommand draftWithPrice(String priceDraft) {
        return new ProductDraftAssistCommand(List.of(), List.of(), "", "", priceDraft, "", "", 0);
    }
}
