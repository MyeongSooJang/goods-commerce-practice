CREATE UNIQUE INDEX uq_orders_auction_buyer
    ON order_service.orders (auction_id, buyer_id)
    WHERE auction_id IS NOT NULL;
