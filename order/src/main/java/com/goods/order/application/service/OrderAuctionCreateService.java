package com.goods.order.application.service;

import com.goods.order.application.dto.AuctionOrderCreateCommand;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.model.Money;
import com.goods.order.domain.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderAuctionCreateService {

    private final OrderRepository orderRepository;
    private final OrderNumberGenerator orderNumberGenerator;

    @Transactional
    public void createFromAuctionWon(AuctionOrderCreateCommand command) {

        if (orderRepository.findByAuctionId(command.auctionId()).isPresent()) {
            log.warn("경매 주문이 이미 존재합니다. auctionId={}", command.auctionId());
            return;
        }

        String orderNumber = orderNumberGenerator.generateUnique();
        AuctionOrderCreateCommand.WonProduct wonProduct = command.wonProduct();

        Order order = Order.createForAuction(
                orderNumber,
                command.auctionId(),
                command.winnerId(),
                wonProduct.auctionTitle(),
                wonProduct.thumbnailKey(),
                wonProduct.paymentDueAt()
        );

        order.addItem(
                wonProduct.productId(),
                wonProduct.sellerId(),
                wonProduct.auctionTitle(),
                new Money(wonProduct.orderPrice()),
                1,
                wonProduct.thumbnailKey()
        );

        orderRepository.save(order);
        log.info("경매 주문 사전 생성 완료. auctionId={}, orderId={}", command.auctionId(), order.getOrderId());
    }
}
