package com.goods.ai.infrastructure.client.dto.response;

import java.util.List;

public record ProductDraftAssistAiResponse(
        String suggestedTitle,
        String suggestedDescription,
        Long suggestedPrice,
        List<String> suggestedKeywords,
        String notes
) {
}
