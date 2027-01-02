-- 입찰 부하테스트 후 정합성 불변식 검증. 각 행은 (검증 이름, 위반 수)이며 모두 0이어야 정상이다.
-- 전제: reset_test_auctions.sql 로 부하테스트 입찰자 30명의 잔액이 5,000,000 으로 초기화된 상태에서 실행한 결과.

-- 1) 경매당 ACTIVE 입찰은 1건
select 'active_duplicate' as invariant, count(*) as violations from (
  select auction_id from auction.bid where status = 'ACTIVE' group by auction_id having count(*) > 1) t
union all
-- 2) 낙찰가 역전 없음
select 'price_inversion', count(*) from auction.bid b1
  join auction.bid b2 on b1.auction_id = b2.auction_id
 where b1.status = 'ACTIVE' and b2.status = 'OUTBID' and b2.bid_price > b1.bid_price
union all
-- 3) 경매당 HELD 보증금은 1건 이하
select 'held_duplicate', count(*) from (
  select auction_id from payment.auction_deposit where status = 'HELD' group by auction_id having count(*) > 1) t
union all
-- 4) 지갑 보존: 잔액 + HELD 금액 = 초기 잔액
select 'wallet_leak', count(*) from payment.wallet w
  left join (select bidder_id, sum(deposit_amount) held from payment.auction_deposit
              where status = 'HELD' group by bidder_id) d on d.bidder_id = w.member_id
 where w.member_id::text like '11111111-1111-1111-1111-1111111111%'
   and w.balance + coalesce(d.held, 0) <> 5000000
union all
-- 5) 접수된 입찰은 모두 최종 상태에 도달 (PENDING 잔존 없음)
select 'pending_left', count(*) from auction.bid where status = 'PENDING'
union all
-- 6) 최고 입찰에는 그 입찰의 보증금(입찰가의 10%)이 잡혀 있음
select 'active_without_deposit', count(*) from auction.bid b
 where b.status = 'ACTIVE'
   and not exists (select 1 from payment.auction_deposit d
                    where d.bid_id = b.bid_id and d.status = 'HELD'
                      and d.deposit_amount = round(b.bid_price * 0.1))
union all
-- 7) 경매 최고가 = 최고 입찰의 가격 = 확정됐던 입찰 중 최고 가격
select 'highest_price_mismatch', count(*) from auction.auction a
 where a.current_highest_price is distinct from
       (select max(b.bid_price) from auction.bid b where b.auction_id = a.auction_id and b.status in ('ACTIVE', 'OUTBID'))
    or a.current_highest_price is distinct from
       (select b.bid_price from auction.bid b where b.auction_id = a.auction_id and b.status = 'ACTIVE');
