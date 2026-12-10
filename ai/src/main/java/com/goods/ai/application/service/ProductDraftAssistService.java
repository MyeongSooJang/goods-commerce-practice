package com.goods.ai.application.service;

import com.goods.ai.application.dto.ProductDraftAssistCommand;
import com.goods.ai.application.dto.ProductDraftAssistResult;
import com.goods.ai.common.exception.AiProductDraftAssistException;
import com.goods.ai.domain.service.ProductDraftAssistExecutionRepository;
import com.goods.ai.domain.service.ProductDraftGenerator;
import java.time.Duration;
import java.util.Optional;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class ProductDraftAssistService {

    private final ProductDraftGenerator productDraftGenerator;
    private final ProductDraftAssistExecutionRepository executionRepository;
    private final ProductDraftAssistFingerprintGenerator fingerprintGenerator;
    private final ProductDraftAssistFallbackFactory fallbackFactory;
    private final ProductDraftAssistResultRefiner resultRefiner;
    private final long lockTtlSeconds;
    private final long resultTtlSeconds;
    private final int waitTimeoutMs;
    private final int pollIntervalMs;

    public ProductDraftAssistService(
            ProductDraftGenerator productDraftGenerator,
            ProductDraftAssistExecutionRepository executionRepository,
            ProductDraftAssistFingerprintGenerator fingerprintGenerator,
            ProductDraftAssistFallbackFactory fallbackFactory,
            ProductDraftAssistResultRefiner resultRefiner,
            @Value("${ai.product-draft.assist.lock-ttl-seconds}") long lockTtlSeconds,
            @Value("${ai.product-draft.assist.result-ttl-seconds}") long resultTtlSeconds,
            @Value("${ai.product-draft.assist.wait-timeout-ms}") int waitTimeoutMs,
            @Value("${ai.product-draft.assist.poll-interval-ms}") int pollIntervalMs
    ) {
        this.productDraftGenerator = productDraftGenerator;
        this.executionRepository = executionRepository;
        this.fingerprintGenerator = fingerprintGenerator;
        this.fallbackFactory = fallbackFactory;
        this.resultRefiner = resultRefiner;
        this.lockTtlSeconds = lockTtlSeconds;
        this.resultTtlSeconds = resultTtlSeconds;
        this.waitTimeoutMs = waitTimeoutMs;
        this.pollIntervalMs = pollIntervalMs;
    }

    public ProductDraftAssistResult createProductDraft(ProductDraftAssistCommand command) {
        log.info(
                "Product draft assist requested. imageCount={}, inputFieldCount={}, categoryName={}, categoryPathText={}, thumbnailIndex={}",
                command.images().size(),
                command.inputFields().size(),
                command.categoryName(),
                command.categoryPathText(),
                command.thumbnailIndex()
        );

        String fingerprint = fingerprintGenerator.generate(command);
        Optional<ProductDraftAssistResult> cachedResult = executionRepository.findCachedResult(fingerprint);
        if (cachedResult.isPresent()) {
            log.info("Product draft assist cache hit. fingerprint={}", fingerprint);
            return resultRefiner.refine(cachedResult.get());
        }

        ProductDraftAssistResult fallbackResult = fallbackFactory.create(
                command,
                "AI 추천이 불안정할 수 있어 현재 입력값 기준 초안을 우선 반환했습니다."
        );

        boolean locked = executionRepository.tryLock(
                fingerprint,
                Duration.ofSeconds(sanitizeLockTtlSeconds())
        );
        if (!locked) {
            Optional<ProductDraftAssistResult> waitedResult = waitForCachedResult(fingerprint);
            if (waitedResult.isPresent()) {
                log.info("Product draft assist reused cached result after wait. fingerprint={}", fingerprint);
                return resultRefiner.refine(waitedResult.get());
            }
            return resultRefiner.refine(fallbackResult);
        }

        try {
            ProductDraftAssistResult generatedResult = productDraftGenerator.generate(command);
            ProductDraftAssistResult mergedResult = fallbackFactory.merge(generatedResult, fallbackResult);
            ProductDraftAssistResult refinedResult = resultRefiner.refine(mergedResult);
            executionRepository.cacheResult(
                    fingerprint,
                    refinedResult,
                    Duration.ofSeconds(sanitizeResultTtlSeconds())
            );
            return refinedResult;
        } catch (AiProductDraftAssistException e) {
            log.warn("Product draft assist fallback applied. reason={}", e.getMessage(), e);
            ProductDraftAssistResult refinedFallback = resultRefiner.refine(fallbackResult);
            executionRepository.cacheResult(
                    fingerprint,
                    refinedFallback,
                    Duration.ofSeconds(sanitizeResultTtlSeconds())
            );
            return refinedFallback;
        } finally {
            executionRepository.unlock(fingerprint);
        }
    }

    private Optional<ProductDraftAssistResult> waitForCachedResult(String fingerprint) {
        long waitTimeoutMs = sanitizeWaitTimeoutMs();
        long pollIntervalMs = sanitizePollIntervalMs();
        long deadline = System.currentTimeMillis() + waitTimeoutMs;

        while (System.currentTimeMillis() < deadline) {
            Optional<ProductDraftAssistResult> cachedResult = executionRepository.findCachedResult(fingerprint);
            if (cachedResult.isPresent()) {
                return cachedResult;
            }

            try {
                Thread.sleep(pollIntervalMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return Optional.empty();
            }
        }

        return Optional.empty();
    }

    private long sanitizeLockTtlSeconds() {
        return lockTtlSeconds > 0 ? lockTtlSeconds : 30L;
    }

    private long sanitizeResultTtlSeconds() {
        return resultTtlSeconds > 0 ? resultTtlSeconds : 60L;
    }

    private int sanitizeWaitTimeoutMs() {
        return waitTimeoutMs > 0 ? waitTimeoutMs : 2000;
    }

    private int sanitizePollIntervalMs() {
        return pollIntervalMs > 0 ? pollIntervalMs : 150;
    }
}
