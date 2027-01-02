package com.goods.order.application.service;

import com.goods.order.application.dto.AuctionOrderCreateCommand;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.model.Money;
import com.goods.order.domain.repository.OrderRepository;
import java.time.LocalDateTime;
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
    private final OrderAuctionCancelService orderAuctionCancelService;

    @Transactional
    public void createFromAuctionWon(AuctionOrderCreateCommand command) {

        if (orderRepository.existsByAuctionId(command.auctionId())) {
            log.warn("경매 주문이 이미 존재합니다. auctionId={}, winnerId={}", command.auctionId(), command.winnerId());
            return;
        }
        createOrder(command);
    }

    @Transactional
    public void createFromSecondWon(AuctionOrderCreateCommand command, LocalDateTime now) {
        if (orderRepository.existsByAuctionIdAndBuyerId(command.auctionId(), command.winnerId())) {
            log.warn("2위의 경매 주문이 이미 존재합니다. auctionId={}, winnerId={}", command.auctionId(), command.winnerId());
            return;
        }
        orderAuctionCancelService.cancelUnpaidOrders(command.auctionId(), now);
        createOrder(command);
    }

    private void createOrder(AuctionOrderCreateCommand command) {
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
        order.recordAuctionDeposit(
                Money.ofNullable(wonProduct.finalPrice()),
                new Money(wonProduct.orderPrice())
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
