ALTER TABLE auction.bid
    ADD COLUMN gave_up_at TIMESTAMP,
    ADD COLUMN deposit_return_requested_at TIMESTAMP;

UPDATE auction.bid
SET gave_up_at = updated_at
WHERE status = 'FORFEITED'
  AND (missed_payment_due_at IS NULL OR updated_at < missed_payment_due_at);
