package com.goods.member.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.goods.member.domain.exception.AccountVerificationNotAllowedException;
import com.goods.member.domain.entity.Member;
import com.goods.member.domain.entity.Seller;
import com.goods.member.domain.enumtype.MemberStatus;
import com.goods.member.domain.repository.MemberRepository;
import com.goods.member.domain.repository.SellerRepository;
import com.goods.member.application.port.AccountEncryptionPort;
import com.goods.member.application.port.MemberEventPort;
import com.goods.member.application.port.dto.AccountVerificationSession;
import com.goods.member.application.port.AccountVerificationSessionPort;
import com.goods.member.application.port.dto.SellerDraft;
import com.goods.member.application.port.SellerDraftPort;
import com.goods.common.security.auth.enumtype.MemberRole;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SellerPromotionServiceTest {

    private static final String SESSION_ID = "av_test_session";
    private static final String DRAFT_ID = "ad_test_draft";
    private static final LocalDateTime VERIFIED_AT = LocalDateTime.of(2027, 1, 1, 12, 0);

    @Mock
    private AccountVerificationSessionPort sessionStore;

    @Mock
    private SellerDraftPort sellerDraftStore;

    @Mock
    private SellerRepository sellerPersistencePort;

    @Mock
    private MemberRepository memberPersistencePort;

    @Mock
    private AccountEncryptionPort accountEncryptionService;

    @Mock
    private MemberEventPort memberEventPort;

    @Test
    void 판매자가_아닌_회원이_계좌를_인증하면_판매자로_승격된다() {
        SellerPromotionService service = new SellerPromotionService(
                sessionStore,
                sellerDraftStore,
                sellerPersistencePort,
                memberPersistencePort,
                accountEncryptionService,
                memberEventPort
        );

        UUID memberId = UUID.randomUUID();
        String sessionId = "av_test_session";
        String draftId = "ad_test_draft";
        LocalDateTime now = LocalDateTime.now();
        AccountVerificationSession session = AccountVerificationSession.create(
                sessionId,
                memberId,
                draftId,
                "code-hash",
                now.minusMinutes(1),
                now.plusMinutes(4)
        );
        session.markVerified(now);
        SellerDraft draft = SellerDraft.create(
                draftId,
                memberId,
                sessionId,
                "KAKAO",
                "encrypted-account-number",
                "123-****-0123",
                now
        );
        Member member = createMember(memberId);

        when(sessionStore.findSession(sessionId)).thenReturn(Optional.of(session));
        when(sellerDraftStore.findDraft(draftId)).thenReturn(Optional.of(draft));
        when(sellerPersistencePort.findByMemberId(memberId)).thenReturn(Optional.empty());
        when(memberPersistencePort.findById(memberId)).thenReturn(Optional.of(member));
        when(accountEncryptionService.decrypt("encrypted-account-number")).thenReturn("1234567890123");
        when(sellerPersistencePort.save(org.mockito.ArgumentMatchers.any(Seller.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.applyVerifiedAccount(memberId, sessionId);

        ArgumentCaptor<Seller> sellerCaptor = ArgumentCaptor.forClass(Seller.class);
        verify(sellerPersistencePort).save(sellerCaptor.capture());
        Seller savedSeller = sellerCaptor.getValue();
        assertEquals(memberId, savedSeller.getMemberId());
        assertEquals("KAKAO", savedSeller.getBankName());
        assertEquals("1234567890123", savedSeller.getAccount());
        assertEquals(MemberRole.SELLER, member.getRole());
        verify(memberEventPort).publishSellerPromoted(member, savedSeller);
        verify(sellerDraftStore).deleteDraft(draftId);
        verify(sellerDraftStore).deleteCurrentDraft(memberId);
    }

    @Test
    void 인증이_끝나지_않은_계좌는_반영할_수_없다() {
        SellerPromotionService service = new SellerPromotionService(
                sessionStore,
                sellerDraftStore,
                sellerPersistencePort,
                memberPersistencePort,
                accountEncryptionService,
                memberEventPort
        );

        UUID memberId = UUID.randomUUID();
        String sessionId = "av_test_session";
        LocalDateTime now = LocalDateTime.now();
        AccountVerificationSession session = AccountVerificationSession.create(
                sessionId,
                memberId,
                "ad_test_draft",
                "code-hash",
                now.minusMinutes(1),
                now.plusMinutes(4)
        );

        when(sessionStore.findSession(sessionId)).thenReturn(Optional.of(session));

        assertThrows(
                AccountVerificationNotAllowedException.class,
                () -> service.applyVerifiedAccount(memberId, sessionId)
        );

        verify(sellerDraftStore, never()).deleteDraft(org.mockito.ArgumentMatchers.anyString());
        verify(memberEventPort, never()).publishSellerPromoted(org.mockito.ArgumentMatchers.any(Member.class), org.mockito.ArgumentMatchers.any(Seller.class));
    }

    @Test
    void 이미_등록된_판매자가_새_계좌를_인증하면_계좌가_바뀐다() {
        UUID memberId = UUID.randomUUID();
        Seller seller = seller(memberId);
        prepareVerifiedAccount(memberId, "신한은행", "110123456789");
        when(sellerPersistencePort.findByMemberId(memberId)).thenReturn(Optional.of(seller));

        service().applyVerifiedAccount(memberId, SESSION_ID);

        assertEquals("신한은행", seller.getBankName());
        assertEquals("110123456789", seller.getAccount());
        verify(sellerDraftStore).deleteDraft(DRAFT_ID);
        verify(sellerDraftStore).deleteCurrentDraft(memberId);
    }

    @Test
    void 이미_등록된_판매자가_계좌를_바꿔도_판매자_승격_이벤트를_보내지_않는다() {
        UUID memberId = UUID.randomUUID();
        prepareVerifiedAccount(memberId, "신한은행", "110123456789");
        when(sellerPersistencePort.findByMemberId(memberId)).thenReturn(Optional.of(seller(memberId)));

        service().applyVerifiedAccount(memberId, SESSION_ID);

        verify(memberEventPort, never()).publishSellerPromoted(any(Member.class), any(Seller.class));
    }

    private SellerPromotionService service() {
        return new SellerPromotionService(
                sessionStore,
                sellerDraftStore,
                sellerPersistencePort,
                memberPersistencePort,
                accountEncryptionService,
                memberEventPort
        );
    }

    private Seller seller(UUID memberId) {
        return Seller.create(UUID.randomUUID(), memberId, "국민은행", "11122223333", VERIFIED_AT.minusDays(30));
    }

    private void prepareVerifiedAccount(UUID memberId, String bankName, String account) {
        AccountVerificationSession session = AccountVerificationSession.create(
                SESSION_ID,
                memberId,
                DRAFT_ID,
                "code-hash",
                VERIFIED_AT.minusMinutes(1),
                VERIFIED_AT.plusMinutes(4)
        );
        session.markVerified(VERIFIED_AT);
        SellerDraft draft = SellerDraft.create(
                DRAFT_ID,
                memberId,
                SESSION_ID,
                bankName,
                "encrypted-account-number",
                "110-****-6789",
                VERIFIED_AT
        );
        when(sessionStore.findSession(SESSION_ID)).thenReturn(Optional.of(session));
        when(sellerDraftStore.findDraft(DRAFT_ID)).thenReturn(Optional.of(draft));
        when(accountEncryptionService.decrypt("encrypted-account-number")).thenReturn(account);
    }

    private Member createMember(UUID memberId) {
        LocalDateTime now = LocalDateTime.now();
        return Member.create(
                memberId,
                "member@test.com",
                "encoded-password",
                "tester",
                null,
                null,
                null,
                MemberRole.USER,
                MemberStatus.ACTIVE,
                now,
                now
        );
    }
}
