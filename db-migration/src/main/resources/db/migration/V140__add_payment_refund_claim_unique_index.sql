CREATE UNIQUE INDEX uq_claims_payment_refund_order_item
    ON order_service.claims (order_item_id)
    WHERE type = 'PAYMENT_REFUND';
