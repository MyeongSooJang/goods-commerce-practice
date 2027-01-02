CREATE TABLE payment.auction_deposit_forfeiture (
    auction_deposit_forfeiture_id UUID PRIMARY KEY,
    auction_deposit_id UUID NOT NULL,
    bid_id UUID NOT NULL,
    auction_id UUID NOT NULL,
    bidder_id UUID NOT NULL,
    forfeited_amount BIGINT NOT NULL,
    reason VARCHAR(30) NOT NULL,
    forfeited_at TIMESTAMP NOT NULL,
    returned_at TIMESTAMP,
    CONSTRAINT uk_auction_deposit_forfeiture_deposit_id UNIQUE (auction_deposit_id)
);

CREATE INDEX IF NOT EXISTS idx_auction_deposit_forfeiture_forfeited_at
    ON payment.auction_deposit_forfeiture (forfeited_at);
