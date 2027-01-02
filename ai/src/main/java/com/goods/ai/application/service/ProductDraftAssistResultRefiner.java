package com.goods.ai.application.service;

import com.goods.ai.application.dto.ProductDraftAssistResult;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class ProductDraftAssistResultRefiner {

    private static final int DEFAULT_KEYWORD_LIMIT = 5;

    public ProductDraftAssistResult refine(ProductDraftAssistResult result) {
        return new ProductDraftAssistResult(
                normalize(result.suggestedTitle()),
                normalize(result.suggestedDescription()),
                Math.max(0L, result.suggestedPrice()),
                refineKeywords(result.suggestedKeywords()),
                normalize(result.notes())
        );
    }

    private List<String> refineKeywords(List<String> keywords) {
        if (keywords == null || keywords.isEmpty()) {
            return List.of();
        }

        return keywords.stream()
                .map(this::normalize)
                .filter(keyword -> !keyword.isBlank())
                .distinct()
                .limit(DEFAULT_KEYWORD_LIMIT)
                .toList();
    }

    private String normalize(String value) {
        if (value == null) {
            return "";
        }
        return value.trim();
    }
}
