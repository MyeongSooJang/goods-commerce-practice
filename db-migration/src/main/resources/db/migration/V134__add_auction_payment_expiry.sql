ALTER TABLE auction.auction
    ADD COLUMN payment_reminded_at TIMESTAMP;

ALTER TABLE auction.auction DROP CONSTRAINT chk_auction_status;
ALTER TABLE auction.auction ADD CONSTRAINT chk_auction_status
    CHECK (status IN (
        'WAITING',
        'ONGOING',
        'PENDING_PAYMENT',
        'COMPLETED',
        'FAILED',
        'CANCELED'
    ));

ALTER TABLE auction.bid
    ADD COLUMN missed_payment_due_at TIMESTAMP;

ALTER TABLE auction.bid DROP CONSTRAINT chk_bid_status;
ALTER TABLE auction.bid ADD CONSTRAINT chk_bid_status
    CHECK (status IN (
        'PENDING',
        'ACTIVE',
        'OUTBID',
        'WINNING',
        'CANCELED',
        'PAYMENT_COMPLETED',
        'INHERITED',
        'FORFEITED',
        'LAPSED'
    ));
