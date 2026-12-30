package com.goods.order.application.service;

import com.goods.order.application.dto.ClaimItemCommand;
import com.goods.order.application.dto.OrderCancelCommand;
import com.goods.order.application.dto.OrderCancelResult;
import com.goods.order.application.port.OrderEventPort;
import com.goods.order.application.port.dto.response.PaymentRefundResult;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Claim;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.entity.OrderItem;
import com.goods.order.domain.entity.ReturnRequest;
import com.goods.order.domain.enumtype.ClaimType;
import com.goods.order.domain.enumtype.PickupType;
import com.goods.order.domain.enumtype.ResponsibilityType;
import com.goods.order.domain.repository.ClaimRepository;
import com.goods.order.domain.repository.OrderRepository;
import com.goods.order.domain.repository.ReturnRequestRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderCancelService {

    private static final String MOCK_CARRIER = "MOCK_CARRIER";
    private static final String MOCK_RETURN_ADDRESS = "TBD";

    private final OrderRepository orderRepository;
    private final ClaimRepository claimRepository;
    private final ReturnRequestRepository returnRequestRepository;
    private final OrderRefundService orderRefundService;
    private final OrderEventPort orderEventPort;
    private final TransactionTemplate transactionTemplate;

    public OrderCancelResult cancelOrder(UUID orderId, UUID memberId, OrderCancelCommand command) {
        UUID refundRequestId = UUID.randomUUID();
        List<Claim> claims = transactionTemplate.execute(
                status -> startCancel(orderId, memberId, command, refundRequestId)
        );

        int cancelCount = (int) claims.stream().filter(Claim::isCancel).count();
        int returnCount = claims.size() - cancelCount;
        if (cancelCount == 0) {
            return OrderCancelResult.create(orderId, returnCount);
        }

        PaymentRefundResult refundResult = orderRefundService.requestRefund(refundRequestId);
        if (refundResult.isFailed() && returnCount == 0) {
            throw new CustomException(ErrorCode.REFUND_FAILED);
        }
        return OrderCancelResult.create(refundResult, cancelCount, returnCount);
    }

    private List<Claim> startCancel(UUID orderId, UUID memberId, OrderCancelCommand command, UUID refundRequestId) {
        Order order = findOrderForUpdate(orderId);
        validateOrderOwner(order, memberId);

        Map<UUID, OrderItem> itemMap = toItemMap(order);
        List<RequestedItem> requested = resolveRequestedItems(command.items(), itemMap);

        List<RequestedItem> toCancel = filterCancelable(requested);
        List<RequestedItem> toReturn = filterReturnable(requested);

        validateReturnNotDuplicated(toReturn);

        List<Claim> cancelClaims = buildClaims(toCancel, ClaimType.CANCEL, command, command.requesterType().toResponsibility());
        LocalDateTime now = LocalDateTime.now();
        cancelClaims.forEach(claim -> claim.startRefund(refundRequestId, now));

        applyReturnRequest(toReturn);
        List<Claim> returnClaims = buildClaims(toReturn, ClaimType.RETURN, command, null);

        List<Claim> claims = new ArrayList<>(cancelClaims);
        claims.addAll(returnClaims);
        claimRepository.saveAll(claims);
        returnRequestRepository.saveAll(createReturnRequestsWithMockPickup(toReturn, returnClaims));

        if (!toReturn.isEmpty()) {
            List<OrderItem> returnItems = toReturn.stream().map(RequestedItem::item).toList();
            orderEventPort.announceReturnRequested(order, returnItems);
        }
        return claims;
    }

    private Order findOrderForUpdate(UUID orderId) {
        return orderRepository.findByOrderIdForUpdate(orderId)
                .orElseThrow(() -> new CustomException(ErrorCode.ORDER_NOT_FOUND));
    }

    private void validateOrderOwner(Order order, UUID memberId) {
        if (!order.getBuyerId().equals(memberId)) {
            throw new CustomException(ErrorCode.ORDER_FORBIDDEN);
        }
    }

    private Map<UUID, OrderItem> toItemMap(Order order) {
        return order.getItems().stream()
                .collect(Collectors.toMap(OrderItem::getOrderItemId, Function.identity()));
    }

    private List<RequestedItem> resolveRequestedItems(List<ClaimItemCommand> requests, Map<UUID, OrderItem> itemMap) {
        return requests.stream()
                .map(req -> {
                    OrderItem item = itemMap.get(req.orderItemId());
                    if (item == null) {
                        throw new CustomException(ErrorCode.ORDER_ITEM_NOT_FOUND);
                    }
                    log.info("[cancelOrder] requested orderItemId={}, status={}, canCancel={}, canReturn={}",
                            item.getOrderItemId(), item.getStatus(), item.canCancel(), item.canReturn());
                    if (!item.canCancel() && !item.canReturn()) {
                        throw new CustomException(ErrorCode.ORDER_ITEM_NOT_CLAIMABLE);
                    }
                    return new RequestedItem(item, req.reason(), req.detailReason());
                })
                .toList();
    }

    private List<RequestedItem> filterCancelable(List<RequestedItem> requested) {
        return requested.stream()
                .filter(r -> r.item().canCancel())
                .toList();
    }

    private List<RequestedItem> filterReturnable(List<RequestedItem> requested) {
        return requested.stream()
                .filter(r -> r.item().canReturn())
                .toList();
    }

    private void validateReturnNotDuplicated(List<RequestedItem> toReturn) {
        for (RequestedItem r : toReturn) {
            if (returnRequestRepository.existsActiveByOrderItemId(r.item().getOrderItemId())) {
                log.warn("[cancelOrder] RETURN_ALREADY_REQUESTED blocked. orderItemId={}, itemStatus={}",
                        r.item().getOrderItemId(), r.item().getStatus());
                throw new CustomException(ErrorCode.RETURN_ALREADY_REQUESTED);
            }
        }
    }

    private void applyReturnRequest(List<RequestedItem> toReturn) {
        toReturn.forEach(r -> r.item().requestReturn());
    }

    private List<Claim> buildClaims(
            List<RequestedItem> requested,
            ClaimType type,
            OrderCancelCommand command,
            ResponsibilityType responsibilityType
    ) {
        return requested.stream()
                .map(r -> Claim.create(
                        r.item(),
                        r.item().getSellerId(),
                        type,
                        r.reason(),
                        r.detailReason(),
                        command.requesterType(),
                        responsibilityType
                ))
                .toList();
    }

    private List<ReturnRequest> createReturnRequestsWithMockPickup(List<RequestedItem> toReturn, List<Claim> claims) {
        Map<UUID, Claim> claimByOrderItemId = claims.stream()
                .filter(c -> c.getType() == ClaimType.RETURN)
                .collect(Collectors.toMap(c -> c.getOrderItem().getOrderItemId(), Function.identity()));

        return toReturn.stream()
                .map(r -> {
                    Claim claim = claimByOrderItemId.get(r.item().getOrderItemId());
                    ReturnRequest returnRequest = ReturnRequest.create(
                            claim,
                            r.item(),
                            r.item().getSellerId(),
                            PickupType.PICKUP_REQUEST,
                            MOCK_RETURN_ADDRESS
                    );
                    // TODO: 실제 운영에선 carrier API 연동으로 송장 발급 + 상태 전이
                    returnRequest.registerTracking(MOCK_CARRIER, generateMockTrackingNumber());
                    returnRequest.requestPickup();
                    returnRequest.confirmPickup();
                    return returnRequest;
                })
                .toList();
    }

    private String generateMockTrackingNumber() {
        return "MOCK-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase();
    }

    private record RequestedItem(OrderItem item, String reason, String detailReason) {
    }
}
