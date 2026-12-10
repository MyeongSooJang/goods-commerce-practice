package com.goods.ai.application.cache;

/** 추천 결과 캐시 이름. Service의 캐시 어노테이션과 infrastructure의 CacheManager 설정이 함께 쓴다. */
public final class RecommendationCacheNames {

    public static final String RECOMMENDATION = "ai:recommendation:products";

    private RecommendationCacheNames() {
    }
}
