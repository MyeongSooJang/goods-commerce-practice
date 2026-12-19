UPDATE payment.wallet_transaction
SET reference_type = 'SETTLEMENT'
WHERE reference_type IN ('MONTHLY_SETTLEMENT', 'PARTIAL_SETTLEMENT');
