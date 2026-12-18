-- created_at은 requested_at과, updated_at은 requested_at 또는 processed_at과 항상 같은 값이라 삭제한다.
ALTER TABLE payment.withdraw_request
    DROP COLUMN IF EXISTS created_at,
    DROP COLUMN IF EXISTS updated_at;
