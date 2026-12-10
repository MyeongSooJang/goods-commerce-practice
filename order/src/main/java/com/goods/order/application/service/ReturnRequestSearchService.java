package com.goods.order.application.service;

import com.goods.order.application.dto.ReturnRequestListItemResult;
import com.goods.order.domain.enumtype.ReturnRequestStatus;
import com.goods.order.domain.repository.ReturnRequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ReturnRequestSearchService {

    private final ReturnRequestRepository returnRequestRepository;

    public Page<ReturnRequestListItemResult> findForSeller(
            UUID sellerMemberId,
            ReturnRequestStatus status,
            Pageable pageable
    ) {
        ReturnRequestStatus targetStatus = status != null ? status : ReturnRequestStatus.RECEIVED;
        return returnRequestRepository
                .findBySellerIdAndStatus(sellerMemberId, targetStatus, pageable)
                .map(ReturnRequestListItemResult::from);
    }
}
