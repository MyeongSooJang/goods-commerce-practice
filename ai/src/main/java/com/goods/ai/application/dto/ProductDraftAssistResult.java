package com.goods.ai.application.dto;

import java.util.List;

public record ProductDraftAssistResult(
        String suggestedTitle,
        String suggestedDescription,
        long suggestedPrice,
        List<String> suggestedKeywords,
        String notes
) {
}
