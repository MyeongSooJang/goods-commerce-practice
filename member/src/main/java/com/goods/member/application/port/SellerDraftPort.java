package com.goods.member.application.port;

import com.goods.member.application.port.dto.SellerDraft;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

public interface SellerDraftPort {

    void saveDraft(SellerDraft draft, Duration ttl);

    Optional<SellerDraft> findDraft(String draftId);

    Optional<String> findCurrentDraftId(UUID memberId);

    void saveCurrentDraft(UUID memberId, String draftId, Duration ttl);

    void deleteDraft(String draftId);

    void deleteCurrentDraft(UUID memberId);
}
