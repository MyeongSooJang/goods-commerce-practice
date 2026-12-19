package com.goods.payment.application.service;

import com.goods.payment.application.dto.OrderPaymentApiCommand;
import com.goods.payment.application.dto.OrderPaymentApiResult;
import com.goods.payment.application.dto.OrderPaymentCommand;
import com.goods.payment.application.dto.OrderPaymentFailureCode;
import com.goods.payment.application.dto.OrderPaymentResult;
import com.goods.payment.application.port.PaymentEventPort;
import com.goods.payment.common.exception.InsufficientWalletBalanceException;
import com.goods.payment.common.exception.InvalidOrderPaymentRequestException;
import com.goods.payment.common.exception.WalletNotFoundException;
import com.goods.payment.domain.entity.OrderPayment;
import com.goods.payment.domain.entity.OrderPaymentAllocation;
import com.goods.payment.domain.entity.Wallet;
import com.goods.payment.domain.entity.WalletTransaction;
import com.goods.payment.domain.enumtype.OrderPaymentMethod;
import com.goods.payment.domain.model.Money;
import com.goods.payment.domain.model.OrderEscrows;
import com.goods.payment.domain.model.OrderPaymentLines;
import com.goods.payment.domain.repository.EscrowRepository;
import com.goods.payment.domain.repository.OrderPaymentAllocationRepository;
import com.goods.payment.domain.repository.OrderPaymentRepository;
import com.goods.payment.domain.repository.WalletRepository;
import com.goods.payment.domain.repository.WalletTransactionRepository;
import com.goods.payment.domain.service.IdGenerator;
import com.goods.payment.domain.service.TimeProvider;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
public class OrderPaymentService {

    private static final String SUCCESS_STATUS = "SUCCESS";
    private static final String FAILED_STATUS = "FAILED";

    private final WalletRepository walletRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    private final EscrowRepository escrowRepository;
    private final OrderPaymentRepository orderPaymentRepository;
    private final OrderPaymentAllocationRepository orderPaymentAllocationRepository;
    private final PaymentEventPort paymentEventPort;
    private final IdGenerator idGenerator;
    private final TimeProvider timeProvider;
    private final TransactionTemplate transactionTemplate;

    public OrderPaymentApiResult payOrder(OrderPaymentApiCommand request) {
        validateRequest(request);
        try {
            OrderPaymentCommand command = new OrderPaymentCommand(
                    request.orderId(),
                    request.buyerId(),
                    request.totalPrice(),
                    request.createPaymentLines());
            transactionTemplate.execute(status -> holdPayment(command));
            return succeed(request);
        } catch (WalletNotFoundException e) {
            return fail(request, OrderPaymentFailureCode.WALLET_NOT_FOUND);
        } catch (InsufficientWalletBalanceException e) {
            return fail(request, OrderPaymentFailureCode.INSUFFICIENT_BALANCE);
        } catch (IllegalArgumentException e) {
            return fail(request, OrderPaymentFailureCode.INSUFFICIENT_BALANCE);
        } catch (InvalidOrderPaymentRequestException e) {
            return fail(request, OrderPaymentFailureCode.INVALID_REQUEST);
        } catch (RuntimeException e) {
            return fail(request, OrderPaymentFailureCode.INTERNAL_ERROR);
        }
    }

    OrderPaymentResult holdPayment(OrderPaymentCommand command) {
        if (escrowRepository.existsByOrderId(command.orderId())) {
            return findExistingResult(command, new OrderEscrows(escrowRepository.findAllByOrderId(command.orderId())));
        }

        Wallet buyerWallet = walletRepository.findByMemberId(command.buyerMemberId())
                .orElseThrow(WalletNotFoundException::new);

        LocalDateTime now = timeProvider.now();
        Money orderAmount = new Money(command.orderAmount().longValueExact());
        WalletTransaction purchaseTransaction = buyerWallet.payOrder(
                idGenerator.generateUuid(),
                orderAmount,
                command.orderId(),
                now);
        OrderEscrows heldEscrows = OrderEscrows.hold(
                command.orderId(),
                command.paymentLines(),
                idGenerator,
                now);

        walletRepository.save(buyerWallet);
        walletTransactionRepository.save(purchaseTransaction);
        escrowRepository.saveAll(heldEscrows.findEscrows());
        saveOrderPaymentRecords(command, purchaseTransaction.getId(), now);

        return new OrderPaymentResult(
                command.orderId(),
                buyerWallet.getId(),
                heldEscrows.findEscrowIds(),
                command.orderAmount(),
                BigDecimal.valueOf(buyerWallet.getBalance().amount()));
    }

    private OrderPaymentResult findExistingResult(OrderPaymentCommand command, OrderEscrows existingEscrows) {
        Wallet buyerWallet = walletRepository.findByMemberId(command.buyerMemberId())
                .orElseThrow(WalletNotFoundException::new);

        return new OrderPaymentResult(
                command.orderId(),
                buyerWallet.getId(),
                existingEscrows.findEscrowIds(),
                command.orderAmount(),
                BigDecimal.valueOf(buyerWallet.getBalance().amount()));
    }

    private OrderPaymentApiResult succeed(OrderPaymentApiCommand request) {
        paymentEventPort.announceOrderPaymentSucceeded(request.orderId(), request.buyerId(), request.totalPrice());
        return new OrderPaymentApiResult(
                request.orderId(),
                request.buyerId(),
                request.totalPrice(),
                SUCCESS_STATUS,
                null);
    }

    private OrderPaymentApiResult fail(OrderPaymentApiCommand request, OrderPaymentFailureCode reason) {
        paymentEventPort.announceOrderPaymentFailed(
                request.orderId(),
                request.buyerId(),
                request.totalPrice(),
                reason);
        return new OrderPaymentApiResult(
                request.orderId(),
                request.buyerId(),
                request.totalPrice(),
                FAILED_STATUS,
                reason.name());
    }

    private void validateRequest(OrderPaymentApiCommand request) {
        if (request == null) {
            throw new InvalidOrderPaymentRequestException("주문 결제 API 요청은 필수입니다.");
        }
        if (request.orderId() == null) {
            throw new InvalidOrderPaymentRequestException("주문 ID는 필수입니다.");
        }
        if (request.buyerId() == null) {
            throw new InvalidOrderPaymentRequestException("구매자 ID는 필수입니다.");
        }
        new OrderPaymentLines(request.createPaymentLines()).validatePayableAmount(request.totalPrice());
    }

    private void saveOrderPaymentRecords(OrderPaymentCommand command, UUID walletTransactionId, LocalDateTime paidAt) {
        Money paidAmount = new Money(command.orderAmount().longValueExact());
        OrderPayment orderPayment = OrderPayment.createSucceeded(
                idGenerator.generateUuid(),
                command.orderId(),
                command.buyerMemberId(),
                paidAmount,
                OrderPaymentMethod.WALLET,
                paidAt);
        OrderPayment savedOrderPayment = orderPaymentRepository.save(orderPayment);

        OrderPaymentAllocation walletAllocation = OrderPaymentAllocation.walletAllocation(
                idGenerator.generateUuid(),
                savedOrderPayment.getId(),
                paidAmount,
                walletTransactionId,
                paidAt);
        orderPaymentAllocationRepository.saveAll(List.of(walletAllocation));
    }
}
