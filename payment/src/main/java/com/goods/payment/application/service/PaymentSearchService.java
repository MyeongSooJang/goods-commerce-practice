package com.goods.payment.application.service;

import com.goods.payment.application.dto.ChargeDetailResult;
import com.goods.payment.application.dto.ChargeListItemResult;
import com.goods.payment.application.dto.EscrowTransactionItemResult;
import com.goods.payment.application.dto.OrderPaymentDetailResult;
import com.goods.payment.application.dto.PageCondition;
import com.goods.payment.application.dto.PagedResult;
import com.goods.payment.application.dto.PendingSellerIncomeItemResult;
import com.goods.payment.application.dto.SellerPendingFundsResult;
import com.goods.payment.application.dto.WalletResult;
import com.goods.payment.application.dto.WalletTransactionItemResult;
import com.goods.payment.application.dto.WithdrawRequestResult;
import com.goods.payment.common.exception.ChargeNotFoundException;
import com.goods.payment.common.exception.OrderPaymentNotFoundException;
import com.goods.payment.common.exception.WalletNotFoundException;
import com.goods.payment.domain.entity.Charge;
import com.goods.payment.domain.entity.Escrow;
import com.goods.payment.domain.entity.OrderPayment;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletTransaction;
import com.goods.payment.domain.entity.WithdrawRequest;
import com.goods.payment.domain.model.EscrowEvents;
import com.goods.payment.domain.repository.ChargeRepository;
import com.goods.payment.domain.repository.EscrowRepository;
import com.goods.payment.domain.repository.OrderPaymentRepository;
import com.goods.payment.domain.repository.WalletRepository;
import com.goods.payment.domain.repository.WalletTransactionRepository;
import com.goods.payment.domain.repository.WithdrawRequestRepository;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class PaymentSearchService {

    private final WalletRepository walletRepository;
    private final ChargeRepository chargeRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final EscrowRepository escrowRepository;
    private final WithdrawRequestRepository withdrawRequestRepository;
    private final OrderPaymentRepository orderPaymentRepository;

    public WalletResult findWallet(UUID memberId) {
        Wallet wallet = findWalletEntity(memberId);
        return new WalletResult(wallet);
    }

    public PagedResult<ChargeListItemResult> findAllCharges(UUID memberId, int page, int size) {
        PageCondition pageCondition = new PageCondition(page, size);
        Page<Charge> charges = chargeRepository.findByMemberId(memberId, pageCondition.toPageable("requestedAt"));
        return new PagedResult<>(charges.map(ChargeListItemResult::new));
    }

    public ChargeDetailResult findCharge(UUID memberId, UUID chargeId) {
        Charge charge = chargeRepository.findByIdAndMemberId(chargeId, memberId)
                .orElseThrow(ChargeNotFoundException::new);
        return new ChargeDetailResult(charge);
    }

    public PagedResult<WalletTransactionItemResult> findAllWalletTransactions(UUID memberId, int page, int size) {
        PageCondition pageCondition = new PageCondition(page, size);
        Wallet wallet = findWalletEntity(memberId);
        Page<WalletTransaction> walletTransactions = walletTransactionRepository.findByWalletId(
                wallet.getId(),
                pageCondition.toPageable("createdAt")
        );
        return new PagedResult<>(walletTransactions.map(WalletTransactionItemResult::new));
    }

    public PagedResult<PendingSellerIncomeItemResult> findAllPendingSellerIncomes(UUID memberId, int page, int size) {
        PageCondition pageCondition = new PageCondition(page, size);
        Page<Escrow> escrows = escrowRepository.findPendingBySellerMemberId(
                memberId,
                pageCondition.toPageable("createdAt")
        );
        return new PagedResult<>(escrows.map(PendingSellerIncomeItemResult::new));
    }

    public PagedResult<WithdrawRequestResult> findAllWithdrawRequests(UUID memberId, int page, int size) {
        PageCondition pageCondition = new PageCondition(page, size);
        Page<WithdrawRequest> withdrawRequests = withdrawRequestRepository.findByMemberId(
                memberId,
                pageCondition.toPageable("requestedAt")
        );
        return new PagedResult<>(withdrawRequests.map(WithdrawRequestResult::new));
    }

    public SellerPendingFundsResult findSellerPendingFunds(UUID sellerId) {
        boolean hasPendingIncome = escrowRepository.existsPendingBySellerMemberId(sellerId);
        boolean hasPendingWithdrawRequest = withdrawRequestRepository.existsProcessingByMemberId(sellerId);
        return new SellerPendingFundsResult(hasPendingIncome, hasPendingWithdrawRequest);
    }

    public OrderPaymentDetailResult findOrderPayment(UUID memberId, UUID orderId) {
        OrderPayment orderPayment = orderPaymentRepository.findByOrderIdAndBuyerMemberId(orderId, memberId)
                .orElseThrow(OrderPaymentNotFoundException::new);
        return new OrderPaymentDetailResult(orderPayment);
    }

    public List<EscrowTransactionItemResult> findAllEscrowTransactions(UUID sellerMemberId, UUID orderId) {
        List<Escrow> escrows = escrowRepository.findAllByOrderIdAndSellerMemberId(orderId, sellerMemberId);
        return new EscrowEvents(escrows).getEvents().stream()
                .map(EscrowTransactionItemResult::new)
                .toList();
    }

    private Wallet findWalletEntity(UUID memberId) {
        return walletRepository.findByMemberId(memberId)
                .orElseThrow(WalletNotFoundException::new);
    }
}
