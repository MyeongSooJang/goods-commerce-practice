package com.goods.order.application.service;

import com.goods.order.domain.entity.Order;
import com.goods.order.domain.repository.OrderRepository;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderAuctionCancelService {

    private final OrderRepository orderRepository;

    @Transactional
    public void cancelUnpaidOrders(UUID auctionId, LocalDateTime now) {
        orderRepository.findAllByAuctionIdForUpdate(auctionId)
                .forEach(order -> cancelLostOrder(order, now));
    }

    private void cancelLostOrder(Order order, LocalDateTime now) {
        boolean canceled = order.cancelByLostWin(now);
        log.info("낙찰을 잃은 주문 처리. orderId={}, canceled={}, status={}", order.getOrderId(), canceled, order.getStatus());
    }
}
