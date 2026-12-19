CREATE UNIQUE INDEX IF NOT EXISTS uq_wallet_transaction_settlement_reference
    ON payment.wallet_transaction (reference_id)
    WHERE reference_type = 'SETTLEMENT';
