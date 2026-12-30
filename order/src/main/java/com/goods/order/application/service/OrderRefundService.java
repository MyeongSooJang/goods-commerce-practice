package com.goods.order.application.service;

import com.goods.order.application.port.dto.response.PaymentRefundResult;
import com.goods.order.application.processor.PaymentProcessor;
import com.goods.order.domain.entity.Claim;
import com.goods.order.domain.repository.ClaimRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OrderRefundService {

    private final ClaimRepository claimRepository;
    private final PaymentProcessor paymentProcessor;
    private final OrderRefundResultService orderRefundResultService;

    public PaymentRefundResult requestRefund(UUID refundRequestId) {
        List<Claim> claims = claimRepository.findAllByRefundRequestId(refundRequestId);
        PaymentRefundResult refundResult = paymentProcessor.refund(refundRequestId, claims);
        orderRefundResultService.applyRefundResult(refundRequestId, refundResult);
        return refundResult;
    }
}
