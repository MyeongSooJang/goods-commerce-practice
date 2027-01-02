ALTER TABLE order_service.claims
    DROP CONSTRAINT chk_claim_type;

ALTER TABLE order_service.claims
    ADD CONSTRAINT chk_claim_type CHECK (
        type IN ('CANCEL', 'RETURN', 'EXCHANGE', 'PAYMENT_REFUND')
    );
