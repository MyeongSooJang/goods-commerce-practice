ALTER TABLE order_service.order_items
    DROP CONSTRAINT chk_order_item_status;

ALTER TABLE order_service.order_items
    ADD CONSTRAINT chk_order_item_status CHECK (
        order_item_status IN (
            'PENDING',
            'PREPARING',
            'SHIPPING',
            'DELIVERED',
            'COMPLETED',
            'CANCEL_PROCESSING',
            'CANCELED',
            'RETURN_REQUESTED'
        )
    );

ALTER TABLE order_service.claims
    DROP CONSTRAINT chk_claim_status;

ALTER TABLE order_service.claims
    ADD CONSTRAINT chk_claim_status CHECK (
        status IN ('REQUESTED', 'APPROVED', 'REFUND_PROCESSING', 'REJECTED', 'COMPLETED')
    );

ALTER TABLE order_service.return_requests
    DROP CONSTRAINT chk_return_request_status;

ALTER TABLE order_service.return_requests
    ADD CONSTRAINT chk_return_request_status CHECK (
        status IN (
            'REQUESTED',
            'PICKUP_REQUESTED',
            'PICKED_UP',
            'RECEIVED',
            'REFUND_PROCESSING',
            'COMPLETED',
            'FAILED'
        )
    );

-- payment에 보낸 환불 요청 ID. 함께 취소한 항목의 claim은 같은 값을 갖는다.
ALTER TABLE order_service.claims
    ADD COLUMN refund_request_id UUID;

CREATE INDEX idx_claim_refund_request_id
    ON order_service.claims (refund_request_id);

CREATE INDEX idx_claim_refund_processing_updated_at
    ON order_service.claims (updated_at)
    WHERE status = 'REFUND_PROCESSING';
