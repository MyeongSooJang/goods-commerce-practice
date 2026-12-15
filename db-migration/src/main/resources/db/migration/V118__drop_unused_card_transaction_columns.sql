ALTER TABLE payment.card_transaction
    DROP COLUMN IF EXISTS remaining_amount,
    DROP COLUMN IF EXISTS failure_code;
