package com.goods.payment.application.service;

import com.goods.payment.application.dto.OrderPaymentApiCommand;
import com.goods.payment.application.dto.OrderPaymentApiLineCommand;
import com.goods.payment.application.dto.OrderPaymentApiResult;
import com.goods.payment.application.dto.OrderPaymentCommand;
import com.goods.payment.application.dto.OrderPaymentFailureCode;
import com.goods.payment.application.dto.OrderPaymentLineCommand;
import com.goods.payment.application.dto.OrderPaymentResult;
import com.goods.payment.application.port.PaymentEventPort;
import com.goods.payment.common.exception.InsufficientWalletBalanceException;
import com.goods.payment.common.exception.InvalidOrderPaymentRequestException;
import com.goods.payment.common.exception.WalletNotFoundException;
import java.math.BigDecimal;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * 주문 결제 API 진입 서비스다.
 * 기존 Kafka consumer가 수행하던 요청 검증, orderItem 단위 정규화, 실패 코드 매핑을 담당한다.
 */
@Service
public class OrderPaymentApiService {

    private static final String SUCCESS_STATUS = "SUCCESS";
    private static final String FAILED_STATUS = "FAILED";

    private final OrderPaymentService orderPaymentService;
    private final PaymentEventPort paymentEventPort;

    public OrderPaymentApiService(
            OrderPaymentService orderPaymentService,
            PaymentEventPort paymentEventPort
    ) {
        this.orderPaymentService = orderPaymentService;
        this.paymentEventPort = paymentEventPort;
    }

    public OrderPaymentApiResult payOrder(OrderPaymentApiCommand request) {
        validateRequest(request);
        try {
            OrderPaymentResult result = orderPaymentService.payOrder(new OrderPaymentCommand(
                    request.orderId(),
                    request.buyerId(),
                    toAmount(request.totalPrice()),
                    toPaymentLines(request.orderLines())
            ));
            return successResponse(request, result);
        } catch (WalletNotFoundException e) {
            return failureResponse(request, OrderPaymentFailureCode.WALLET_NOT_FOUND);
        } catch (InsufficientWalletBalanceException e) {
            return failureResponse(request, OrderPaymentFailureCode.INSUFFICIENT_BALANCE);
        } catch (IllegalArgumentException e) {
            return failureResponse(request, OrderPaymentFailureCode.INSUFFICIENT_BALANCE);
        } catch (InvalidOrderPaymentRequestException e) {
            return failureResponse(request, OrderPaymentFailureCode.INVALID_REQUEST);
        } catch (RuntimeException e) {
            return failureResponse(request, OrderPaymentFailureCode.INTERNAL_ERROR);
        }
    }

    private OrderPaymentApiResult successResponse(OrderPaymentApiCommand request, OrderPaymentResult result) {
        paymentEventPort.announceOrderPaymentSucceeded(request.orderId(), request.buyerId(), request.totalPrice());

        return new OrderPaymentApiResult(
                request.orderId(),
                request.buyerId(),
                request.totalPrice(),
                SUCCESS_STATUS,
                null
        );
    }

    private OrderPaymentApiResult failureResponse(
            OrderPaymentApiCommand request,
            OrderPaymentFailureCode reason
    ) {
        paymentEventPort.announceOrderPaymentFailed(
                request.orderId(),
                request.buyerId(),
                request.totalPrice(),
                reason
        );

        return new OrderPaymentApiResult(
                request.orderId(),
                request.buyerId(),
                request.totalPrice(),
                FAILED_STATUS,
                reason.name()
        );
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
        if (request.totalPrice() == null || request.totalPrice().signum() <= 0) {
            throw new InvalidOrderPaymentRequestException("총 결제 금액은 0보다 커야 합니다.");
        }
        if (request.orderLines() == null || request.orderLines().isEmpty()) {
            throw new InvalidOrderPaymentRequestException("orderLines must not be empty.");
        }

        BigDecimal lineTotalAmount = BigDecimal.ZERO;
        Set<UUID> seenOrderItemIds = new HashSet<>();
        for (OrderPaymentApiLineCommand orderLine : request.orderLines()) {
            if (orderLine == null) {
                throw new InvalidOrderPaymentRequestException("orderLines must not contain null.");
            }
            if (orderLine.orderItemId() == null) {
            throw new InvalidOrderPaymentRequestException("주문 항목 ID는 필수입니다.");
            }
            if (!seenOrderItemIds.add(orderLine.orderItemId())) {
            throw new InvalidOrderPaymentRequestException("주문 라인의 주문 항목 ID는 중복될 수 없습니다.");
            }
            if (orderLine.sellerId() == null) {
            throw new InvalidOrderPaymentRequestException("판매자 ID는 필수입니다.");
            }
            if (orderLine.quantity() == null || orderLine.quantity() <= 0) {
            throw new InvalidOrderPaymentRequestException("수량은 0보다 커야 합니다.");
            }
            if (orderLine.lineTotalPrice() == null || orderLine.lineTotalPrice().signum() <= 0) {
            throw new InvalidOrderPaymentRequestException("주문 항목 총액은 0보다 커야 합니다.");
            }
            lineTotalAmount = lineTotalAmount.add(orderLine.lineTotalPrice());
        }

        if (lineTotalAmount.compareTo(request.totalPrice()) != 0) {
            throw new InvalidOrderPaymentRequestException("lineTotalPrice total must equal totalPrice.");
        }
    }

    // orderLines를 orderItem 단위 결제 입력으로 정규화한다.
    private List<OrderPaymentLineCommand> toPaymentLines(List<OrderPaymentApiLineCommand> orderLines) {
        return orderLines.stream()
                .map(line -> new OrderPaymentLineCommand(
                        line.orderItemId(),
                        line.sellerId(),
                        line.lineTotalPrice()
                ))
                .toList();
    }

    // BigDecimal을 결제 금액으로 그대로 반환한다.
    private BigDecimal toAmount(BigDecimal amount) {
        return amount;
    }
}
