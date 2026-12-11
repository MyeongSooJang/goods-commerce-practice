package com.goods.payment.application.service;

import java.math.BigDecimal;
import com.goods.payment.application.dto.ChargeDetailResult;
import com.goods.payment.application.dto.ChargeListItemResult;
import com.goods.payment.application.dto.EscrowTransactionItemResult;
import com.goods.payment.application.dto.OrderPaymentDetailResult;
import com.goods.payment.application.dto.PagedResult;
import com.goods.payment.application.dto.PendingSellerIncomeItemResult;
import com.goods.payment.application.dto.SellerWithdrawalSummaryResult;
import com.goods.payment.application.dto.WalletSummaryResult;
import com.goods.payment.application.dto.WalletTransactionItemResult;
import com.goods.payment.application.dto.WithdrawListItemResult;
import com.goods.payment.common.exception.ChargeNotFoundException;
import com.goods.payment.common.exception.OrderPaymentNotFoundException;
import com.goods.payment.common.exception.WalletNotFoundException;
import com.goods.payment.domain.entity.Charge;
import com.goods.payment.domain.entity.Escrow;
import com.goods.payment.domain.entity.EscrowTransaction;
import com.goods.payment.domain.entity.OrderPayment;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletTransaction;
import com.goods.payment.domain.entity.WithdrawRequest;
import com.goods.payment.domain.repository.ChargeRepository;
import com.goods.payment.domain.repository.EscrowRepository;
import com.goods.payment.domain.repository.EscrowTransactionRepository;
import com.goods.payment.domain.repository.OrderPaymentRepository;
import com.goods.payment.domain.repository.WalletRepository;
import com.goods.payment.domain.repository.WalletTransactionRepository;
import com.goods.payment.domain.repository.WithdrawRequestRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 프론트 마이페이지에서 필요한 payment 조회 유스케이스를 담당한다.
 * 모든 조회는 인증 컨텍스트의 memberId 기준으로 본인 데이터만 반환한다.
 */
@Service
@Transactional(readOnly = true)
public class PaymentSearchService {

    private static final int MAX_PAGE_SIZE = 100;

    private final WalletRepository walletRepository;
    private final ChargeRepository chargeRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final EscrowRepository escrowRepository;
    private final EscrowTransactionRepository escrowTransactionRepository;
    private final WithdrawRequestRepository withdrawRequestRepository;
    private final OrderPaymentRepository orderPaymentRepository;

    public PaymentSearchService(
            WalletRepository walletRepository,
            ChargeRepository chargeRepository,
            WalletTransactionRepository walletTransactionRepository,
            EscrowRepository escrowRepository,
            EscrowTransactionRepository escrowTransactionRepository,
            WithdrawRequestRepository withdrawRequestRepository,
            OrderPaymentRepository orderPaymentRepository
    ) {
        this.walletRepository = walletRepository;
        this.chargeRepository = chargeRepository;
        this.walletTransactionRepository = walletTransactionRepository;
        this.escrowRepository = escrowRepository;
        this.escrowTransactionRepository = escrowTransactionRepository;
        this.withdrawRequestRepository = withdrawRequestRepository;
        this.orderPaymentRepository = orderPaymentRepository;
    }

    /**
     * 회원의 wallet 요약 정보를 조회한다.
     */
    public WalletSummaryResult findWalletSummary(UUID memberId) {
        Wallet wallet = findWallet(memberId);
        return new WalletSummaryResult(
                wallet.getId(),
                wallet.getMemberId(),
                BigDecimal.valueOf(wallet.getBalance().amount()),
                wallet.getUpdatedAt()
        );
    }

    /**
     * 회원의 충전 목록을 최신순으로 조회한다.
     */
    public PagedResult<ChargeListItemResult> findAllCharges(UUID memberId, int page, int size) {
        Page<Charge> chargePage = chargeRepository.findByMemberId(
                memberId,
                createPageRequest(page, size, "requestedAt")
        );

        return toPagedResult(chargePage.map(this::toChargeListItemResult));
    }

    /**
     * 회원의 단건 charge 상세를 조회한다.
     */
    public ChargeDetailResult findChargeDetail(UUID memberId, UUID chargeId) {
        Charge charge = chargeRepository.findByChargeIdAndMemberId(chargeId, memberId)
                .orElseThrow(ChargeNotFoundException::new);

        return new ChargeDetailResult(
                charge.getChargeId(),
                charge.getMemberId(),
                charge.getWalletId(),
                charge.getRequestedAmount(),
                charge.getApprovedAmount(),
                charge.getTossBankCode(),
                charge.getPgOrderId(),
                charge.getPgPaymentKey(),
                charge.getChargeStatus(),
                charge.getRequestedAt(),
                charge.getApprovedAt(),
                charge.getFailedAt(),
                charge.getFailureReason()
        );
    }

    /**
     * 회원 wallet의 거래 내역을 최신순으로 조회한다.
     */
    public PagedResult<WalletTransactionItemResult> findAllTransactions(UUID memberId, int page, int size) {
        Wallet wallet = findWallet(memberId);
        Page<WalletTransaction> transactionPage = walletTransactionRepository.findByWalletId(
                wallet.getId(),
                createPageRequest(page, size, "createdAt")
        );
        return toPagedResult(transactionPage.map(this::toWalletTransactionItemResult));
    }

    /**
     * 판매자 기준 미정산 escrow 목록을 최신순으로 조회한다.
     */
    public PagedResult<PendingSellerIncomeItemResult> findAllPendingSellerIncomes(UUID memberId, int page, int size) {
        Page<Escrow> escrowPage = escrowRepository.findPendingBySellerMemberId(
                memberId,
                createPageRequest(page, size, "createdAt")
        );

        return toPagedResult(escrowPage.map(this::toPendingSellerIncomeItemResult));
    }

    public PagedResult<WithdrawListItemResult> findAllWithdrawRequests(UUID memberId, int page, int size) {
        Page<WithdrawRequest> withdrawRequestPage = withdrawRequestRepository.findByMemberId(
                memberId,
                createPageRequest(page, size, "requestedAt")
        );

        return toPagedResult(withdrawRequestPage.map(this::toWithdrawListItemResult));
    }

    /**
     * 판매자에게 정산 대기 금액(보관 중 에스크로)이나 처리 중인 출금이 있는지 조회한다. 회원 탈퇴 검사에 쓰인다.
     */
    public SellerWithdrawalSummaryResult findSellerWithdrawalSummary(UUID sellerId) {
        return new SellerWithdrawalSummaryResult(escrowRepository.existsPendingBySellerMemberId(sellerId),
                                                 withdrawRequestRepository.existsInProgressByMemberId(sellerId));
    }

    public OrderPaymentDetailResult findOrderPaymentByOrderId(UUID memberId, UUID orderId) {
        OrderPayment orderPayment = orderPaymentRepository.findByOrderIdAndBuyerMemberId(orderId, memberId)
                .orElseThrow(OrderPaymentNotFoundException::new);

        return new OrderPaymentDetailResult(
                orderPayment.getOrderPaymentId(),
                orderPayment.getOrderId(),
                orderPayment.getTotalAmount(),
                orderPayment.getPaymentMethod(),
                orderPayment.getPaymentStatus(),
                orderPayment.getPaidAt()
        );
    }

    public List<EscrowTransactionItemResult> findEscrowTransactionsByOrderId(UUID sellerMemberId, UUID orderId) {
        return escrowTransactionRepository.findAllByOrderIdAndSellerMemberIdOrderByOccurredAtAsc(orderId, sellerMemberId)
                .stream()
                .map(this::toEscrowTransactionItemResult)
                .toList();
    }

    private Wallet findWallet(UUID memberId) {
        return walletRepository.findByMemberId(memberId)
                .orElseThrow(WalletNotFoundException::new);
    }

    private Pageable createPageRequest(int page, int size, String sortBy) {
        if (page < 0) {
            throw new IllegalArgumentException("페이지 번호는 0 이상이어야 합니다.");
        }
        if (size <= 0) {
            throw new IllegalArgumentException("페이지 크기는 1 이상이어야 합니다.");
        }
        if (size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("페이지 크기는 100을 초과할 수 없습니다.");
        }
        return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, sortBy));
    }

    private ChargeListItemResult toChargeListItemResult(Charge charge) {
        return new ChargeListItemResult(
                charge.getChargeId(),
                charge.getRequestedAmount(),
                charge.getApprovedAmount(),
                charge.getChargeStatus(),
                charge.getTossBankCode(),
                charge.getRequestedAt(),
                charge.getApprovedAt(),
                charge.getFailedAt()
        );
    }

    private WalletTransactionItemResult toWalletTransactionItemResult(WalletTransaction walletTransaction) {
        return new WalletTransactionItemResult(
                walletTransaction.getId(),
                walletTransaction.getTransactionType(),
                BigDecimal.valueOf(walletTransaction.getAmount()),
                BigDecimal.valueOf(walletTransaction.getBalanceAfter().amount()),
                walletTransaction.getReferenceType(),
                walletTransaction.getReferenceId(),
                walletTransaction.getDescription(),
                walletTransaction.getCreatedAt()
        );
    }

    private PendingSellerIncomeItemResult toPendingSellerIncomeItemResult(Escrow escrow) {
        return new PendingSellerIncomeItemResult(
                escrow.getEscrowId(),
                escrow.getOrderId(),
                escrow.getAmount(),
                escrow.getEscrowStatus(),
                escrow.getCreatedAt(),
                escrow.getUpdatedAt()
        );
    }

    private EscrowTransactionItemResult toEscrowTransactionItemResult(EscrowTransaction escrowTransaction) {
        return new EscrowTransactionItemResult(
                escrowTransaction.getEscrowTransactionId(),
                escrowTransaction.getEscrowId(),
                escrowTransaction.getOrderId(),
                escrowTransaction.getOrderItemId(),
                escrowTransaction.getSellerMemberId(),
                escrowTransaction.getBuyerMemberId(),
                escrowTransaction.getTransactionType(),
                escrowTransaction.getAmount(),
                escrowTransaction.getBeforeAmount(),
                escrowTransaction.getAfterAmount(),
                escrowTransaction.getReferenceId(),
                escrowTransaction.getReferenceType(),
                escrowTransaction.getDescription(),
                escrowTransaction.getOccurredAt(),
                escrowTransaction.getCreatedAt()
        );
    }

    private WithdrawListItemResult toWithdrawListItemResult(WithdrawRequest withdrawRequest) {
        return new WithdrawListItemResult(
                withdrawRequest.getWithdrawRequestId(),
                withdrawRequest.getAmount().amount(),
                withdrawRequest.getFee().amount(),
                withdrawRequest.getActualAmount().amount(),
                withdrawRequest.getMaskedBankAccount(),
                withdrawRequest.getStatus(),
                withdrawRequest.getRequestedAt(),
                withdrawRequest.getProcessedAt()
        );
    }

    private <T> PagedResult<T> toPagedResult(Page<T> page) {
        return new PagedResult<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.hasNext()
        );
    }
}
