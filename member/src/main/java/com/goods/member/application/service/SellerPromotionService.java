package com.goods.member.application.service;

import com.goods.member.domain.repository.MemberRepository;
import com.goods.member.domain.repository.SellerRepository;
import com.goods.member.application.port.MemberEventPort;
import com.goods.member.domain.exception.AccountVerificationNotAllowedException;
import com.goods.member.domain.exception.AccountVerificationNotFoundException;
import com.goods.member.domain.exception.MemberNotFoundException;
import com.goods.member.domain.entity.Member;
import com.goods.member.domain.entity.Seller;
import com.goods.member.application.port.AccountEncryptionPort;
import com.goods.member.application.port.dto.AccountVerificationSession;
import com.goods.member.application.port.AccountVerificationSessionPort;
import com.goods.member.application.port.dto.SellerDraft;
import com.goods.member.application.port.SellerDraftPort;
import com.goods.common.security.auth.enumtype.MemberRole;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SellerPromotionService {

    private final AccountVerificationSessionPort accountVerificationSessionPort;
    private final SellerDraftPort sellerDraftPort;
    private final SellerRepository sellerRepository;
    private final MemberRepository memberRepository;
    private final AccountEncryptionPort accountEncryptionPort;
    private final MemberEventPort memberEventPort;

    @Transactional
    public void applyVerifiedAccount(UUID memberId, String sessionId) {
        AccountVerificationSession session = accountVerificationSessionPort.findSession(sessionId)
                .orElseThrow(AccountVerificationNotFoundException::new);
        if (!session.belongsTo(memberId)) {
            throw new AccountVerificationNotAllowedException("계좌 인증 세션이 현재 회원에게 속하지 않습니다.");
        }
        if (!session.isVerified()) {
            throw new AccountVerificationNotAllowedException("계좌 인증 세션이 아직 검증되지 않았습니다.");
        }

        SellerDraft draft = sellerDraftPort.findDraft(session.getDraftId())
                .orElseThrow(() -> new IllegalStateException("판매자 등록 초안이 존재하지 않습니다."));

        String accountNumber = accountEncryptionPort.decrypt(draft.getEncryptedAccountNumber());
        sellerRepository.findByMemberId(memberId).ifPresentOrElse(
                seller -> seller.changeAccount(draft.getBankName(), accountNumber),
                () -> registerSeller(memberId, draft.getBankName(), accountNumber)
        );

        sellerDraftPort.deleteDraft(draft.getDraftId());
        sellerDraftPort.deleteCurrentDraft(memberId);
    }

    private void registerSeller(UUID memberId, String bankName, String accountNumber) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(MemberNotFoundException::new);

        LocalDateTime now = LocalDateTime.now();
        Seller seller = Seller.create(UUID.randomUUID(), memberId, bankName, accountNumber, now);

        sellerRepository.save(seller);
        member.changeRole(MemberRole.SELLER, now);
        memberEventPort.publishSellerPromoted(member, seller);
    }
}
