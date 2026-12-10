package com.goods.order.application.service;

import com.goods.order.application.dto.OrderCreateCommand;
import com.goods.order.application.dto.OrderItemCreateCommand;
import com.goods.order.application.port.OrderEventPort;
import com.goods.order.application.port.dto.request.ProductStockDeductRequest;
import com.goods.order.application.port.dto.response.ProductInfo;
import com.goods.order.application.processor.PaymentProcessor;
import com.goods.order.application.processor.ProductProcessor;
import com.goods.order.common.exception.CustomException;
import com.goods.order.common.exception.ErrorCode;
import com.goods.order.domain.entity.Order;
import com.goods.order.domain.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderCreateService {

    private final OrderRepository orderRepository;
    private final ProductProcessor productProcessor;
    private final PaymentProcessor paymentProcessor;
    private final DeliveryCreateService deliveryCreateService;
    private final OrderEventPort orderEventPort;
    private final OrderNumberGenerator orderNumberGenerator;

    @Transactional
    public Order createByDeposit(UUID memberId, OrderCreateCommand command) {
        Order order = createOrder(memberId, command);

        try {
            paymentProcessor.process(order);
        } catch (CustomException e) {
            log.warn("결제 실패. orderId={}", order.getOrderId());
            orderEventPort.announcePaymentFailed(order);
            throw e;
        }

        order.confirm();
        deliveryCreateService.create(order);
        orderEventPort.announceOrderConfirmed(order);

        return order;
    }

    @Transactional
    public Order createByPg(UUID memberId, OrderCreateCommand command) {
        return createOrder(memberId, command);
    }

    private Order createOrder(UUID memberId, OrderCreateCommand command) {
        validateRequest(command);

        List<ProductStockDeductRequest> productRequests = toProductStockDeductRequests(command);
        Map<UUID, ProductInfo> productMap = loadProducts(productRequests, command);

        Order order = buildOrder(memberId, command, productRequests, productMap);
        addOrderItems(order, command.orderItemRequest(), productMap);

        return orderRepository.save(order);
    }

    private void validateRequest(OrderCreateCommand command) {
        if (command.orderItemRequest().isEmpty()) {
            throw new CustomException(ErrorCode.INVALID_INPUT_VALUE);
        }
    }

    private List<ProductStockDeductRequest> toProductStockDeductRequests(OrderCreateCommand command) {
        return command.orderItemRequest().stream()
                .map(item -> new ProductStockDeductRequest(item.productId(), item.quantity()))
                .toList();
    }

    private Map<UUID, ProductInfo> loadProducts(
            List<ProductStockDeductRequest> productRequests,
            OrderCreateCommand command
    ) {
        productProcessor.validateDuplicate(productRequests);

        Map<UUID, ProductInfo> productMap = productProcessor.deductStock(productRequests);
        productProcessor.validateStatus(productMap, command);

        return productMap;
    }

    private Order buildOrder(
            UUID memberId,
            OrderCreateCommand command,
            List<ProductStockDeductRequest> productRequests,
            Map<UUID, ProductInfo> productMap
    ) {
        ProductInfo representativeProduct = getRepresentativeProduct(productRequests, productMap);
        String orderNumber = orderNumberGenerator.generateUnique();

        return Order.create(
                orderNumber,
                memberId,
                command.address(),
                command.addressDetail(),
                command.zipCode(),
                command.receiver(),
                command.receiverPhone(),
                representativeProduct.name(),
                representativeProduct.thumbnailKeySnapshot(),
                productMap.size()
        );
    }

    private ProductInfo getRepresentativeProduct(
            List<ProductStockDeductRequest> productRequests,
            Map<UUID, ProductInfo> productMap
    ) {
        UUID firstProductId = productRequests.get(0).productId();
        ProductInfo representativeProduct = productMap.get(firstProductId);

        if (representativeProduct == null) {
            throw new CustomException(ErrorCode.PRODUCT_NOT_FOUND);
        }

        return representativeProduct;
    }

    private void addOrderItems(
            Order order,
            List<OrderItemCreateCommand> orderItemCommands,
            Map<UUID, ProductInfo> productMap
    ) {
        for (OrderItemCreateCommand item : orderItemCommands) {
            ProductInfo product = productMap.get(item.productId());

            order.addItem(
                    product.productId(),
                    product.sellerId(),
                    product.name(),
                    product.price(),
                    item.quantity(),
                    product.thumbnailKeySnapshot()
            );
        }
    }
}
