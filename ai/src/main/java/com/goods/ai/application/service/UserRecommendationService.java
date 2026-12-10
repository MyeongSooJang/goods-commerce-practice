package com.goods.ai.application.service;

import com.goods.ai.application.dto.RecommendedProductResult;
import com.goods.ai.infrastructure.recommendation.UserRecommendationRedisRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserRecommendationService {

    private final RecommendationService recommendationService;
    private final UserRecommendationRedisRepository userRecommendationRedisRepository;

    public void updateRecommendationsForUser(UUID memberId, UUID productId) {
        List<RecommendedProductResult> results = recommendationService.recommend(productId);
        userRecommendationRedisRepository.save(memberId, results);
        log.debug("사용자 추천 업데이트 완료 memberId={} productId={} count={}", memberId, productId, results.size());
    }

    public List<RecommendedProductResult> getRecommendationsForUser(UUID memberId) {
        return userRecommendationRedisRepository.findByMemberId(memberId);
    }
}
