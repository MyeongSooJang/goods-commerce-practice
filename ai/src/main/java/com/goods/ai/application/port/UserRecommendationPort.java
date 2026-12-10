package com.goods.ai.application.port;

import com.goods.ai.application.dto.RecommendedProductResult;
import java.util.List;
import java.util.UUID;

/** 사용자별 추천 결과를 저장하고 꺼낸다. 저장소와 만료 시간은 구현체가 정한다. */
public interface UserRecommendationPort {

    void save(UUID memberId, List<RecommendedProductResult> results);

    List<RecommendedProductResult> findByMemberId(UUID memberId);
}
