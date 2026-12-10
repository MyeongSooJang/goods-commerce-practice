package com.goods.ai.application.port;

import com.goods.ai.application.dto.ProductDraftAssistResult;
import java.time.Duration;
import java.util.Optional;

public interface ProductDraftAssistExecutionPort {

    Optional<ProductDraftAssistResult> findCachedResult(String fingerprint);

    boolean tryLock(String fingerprint, Duration ttl);

    void cacheResult(String fingerprint, ProductDraftAssistResult result, Duration ttl);

    void unlock(String fingerprint);
}
