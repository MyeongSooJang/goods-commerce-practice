package com.goods.order.application.service;

import com.goods.order.application.dto.ReturnInspectCommand;
import com.goods.order.application.dto.ReturnInspectResult;
import com.goods.order.application.port.dto.response.PaymentRefundResult;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Claim;
import com.goods.order.domain.entity.OrderItem;
import com.goods.order.domain.entity.ReturnRequest;
import com.goods.order.domain.enumtype.InspectionResult;
import com.goods.order.domain.enumtype.OrderItemStatus;
import com.goods.order.domain.repository.ReturnRequestRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReturnInspectService {

    private final ReturnRequestRepository returnRequestRepository;
    private final OrderRefundService orderRefundService;
    private final TransactionTemplate transactionTemplate;

    public ReturnInspectResult inspect(UUID returnRequestId, UUID sellerMemberId, ReturnInspectCommand command) {
        validateRequest(command);

        if (command.inspectionResult() == InspectionResult.PASS) {
            return processPass(returnRequestId, sellerMemberId, command);
        }
        return transactionTemplate.execute(status -> processFail(returnRequestId, sellerMemberId, command));
    }

    private void validateRequest(ReturnInspectCommand command) {
        if (command.inspectionResult() == InspectionResult.PASS && command.responsibilityType() == null) {
            throw new CustomException(ErrorCode.INVALID_INSPECTION_REQUEST);
        }
        if (command.inspectionResult() == InspectionResult.FAIL
                && (command.rejectReason() == null || command.rejectReason().isBlank())) {
            throw new CustomException(ErrorCode.INVALID_INSPECTION_REQUEST);
        }
    }

    private void validateSellerAuthority(ReturnRequest returnRequest, UUID sellerMemberId) {
        if (!returnRequest.getSellerId().equals(sellerMemberId)) {
            throw new CustomException(ErrorCode.ORDER_FORBIDDEN);
        }
    }

    private ReturnRequest findInspectableReturnRequest(UUID returnRequestId, UUID sellerMemberId) {
        ReturnRequest returnRequest = returnRequestRepository.findByIdForUpdate(returnRequestId)
                .orElseThrow(() -> new CustomException(ErrorCode.RETURN_REQUEST_NOT_FOUND));
        validateSellerAuthority(returnRequest, sellerMemberId);
        returnRequest.validateInspectable();
        return returnRequest;
    }

    private ReturnInspectResult processPass(UUID returnRequestId, UUID sellerMemberId, ReturnInspectCommand command) {
        UUID refundRequestId = UUID.randomUUID();
        transactionTemplate.executeWithoutResult(
                status -> startRefund(returnRequestId, sellerMemberId, command, refundRequestId)
        );

        PaymentRefundResult refundResult = orderRefundService.requestRefund(refundRequestId);
        if (refundResult.isFailed()) {
            throw new CustomException(ErrorCode.REFUND_FAILED);
        }
        return ReturnInspectResult.create(returnRequestId, refundResult);
    }

    private void startRefund(
            UUID returnRequestId,
            UUID sellerMemberId,
            ReturnInspectCommand command,
            UUID refundRequestId
    ) {
        ReturnRequest returnRequest = findInspectableReturnRequest(returnRequestId, sellerMemberId);
        returnRequest.getClaim().assignResponsibility(command.responsibilityType());
        returnRequest.startRefund(refundRequestId, LocalDateTime.now());
    }

    private ReturnInspectResult processFail(UUID returnRequestId, UUID sellerMemberId, ReturnInspectCommand command) {
        ReturnRequest returnRequest = findInspectableReturnRequest(returnRequestId, sellerMemberId);
        Claim claim = returnRequest.getClaim();
        OrderItem orderItem = returnRequest.getOrderItem();

        if (command.responsibilityType() != null) {
            claim.assignResponsibility(command.responsibilityType());
        }

        returnRequest.completeInspection(InspectionResult.FAIL);
        returnRequest.fail(command.rejectReason());
        claim.reject(command.rejectReason());

        if (orderItem.getStatus() == OrderItemStatus.RETURN_REQUESTED) {
            orderItem.cancelReturn();
        }

        return new ReturnInspectResult(
                returnRequest.getReturnRequestId(),
                returnRequest.getStatus(),
                InspectionResult.FAIL,
                BigDecimal.ZERO,
                LocalDateTime.now()
        );
    }
}
