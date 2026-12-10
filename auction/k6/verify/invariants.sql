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
select 'pending_left', count(*) from auction.bid where status = 'PENDING';
