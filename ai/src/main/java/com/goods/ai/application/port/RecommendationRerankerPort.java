package com.goods.ai.application.port;

import com.goods.ai.application.dto.RecommendedProductResult;
import java.util.List;
import java.util.UUID;

public interface RecommendationRerankerPort {

    List<UUID> rerank(UUID baseProductId, List<RecommendedProductResult> candidates, int selectCount);
}
