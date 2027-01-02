CREATE UNIQUE INDEX uq_auction_product_in_progress
    ON auction.auction (product_id)
    WHERE status IN ('WAITING', 'ONGOING', 'PENDING_PAYMENT');
