ALTER TABLE payment.payment_refund
    ADD COLUMN auction_id UUID,
    ADD COLUMN auction_deposit_handling VARCHAR(20);
