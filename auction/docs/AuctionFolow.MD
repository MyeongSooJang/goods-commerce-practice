# 경매 구조와 처리 흐름

현재 구현이 **어떻게** 동작하는지를 정리한 문서다. 무엇을 지켜야 하는지는 [requirements.md](requirements.md)에 있다.

## 1. 한눈에 보기

입찰은 **접수 → 확정** 두 단계로 처리한다. 접수는 바로 응답하고, 보증금을 잡는 일은 payment가 Kafka로 이어받는다.

```mermaid
flowchart LR
    U[입찰자] -->|입찰 요청| A[auction<br/>접수 PENDING]
    A -->|보증금 요청| Q1[(Kafka<br/>경매별 한 줄)]
    Q1 --> P[payment<br/>보증금 비교와 차감]
    P -->|성공 또는 실패| Q2[(Kafka<br/>경매별 한 줄)]
    Q2 --> B[auction<br/>확정 ACTIVE 또는 취소 CANCELED]
    B -->|WebSocket| U
```

| 단계 | 하는 일 | 담당 |
|---|---|---|
| 접수 | 입찰 규칙을 검사하고 `PENDING`으로 저장 | auction `BidCreateService` |
| 보증금 | 이미 잡힌 보증금과 비교하고, 이전 입찰자 환불과 새 보증금 차감 | payment `AuctionDepositLedger` |
| 확정 | 최고가 갱신, 마감 연장, 이전 입찰 밀어내기 | auction `BidConfirmationLedger` |
| 안내 | 새 최고가는 모두에게, 실패 이유는 본인에게 전송 | auction `BidBroadcastListener` |
| 마감 | 낙찰 또는 유찰 처리 | auction `AuctionCloseService` |

## 2. 패키지 구조

```
auction/src/main/java/com/goods/auction
├── presentation      REST API, 예외 응답
├── application
│   ├── service       조회 → 도메인 호출 → 저장·이벤트 발행
│   ├── port          AuctionEventPort: 다른 서비스로 보내는 메시지 목록
│   └── event         BidPlacedEvent(확정), BidFailedEvent(실패)
├── domain
│   ├── entity        Auction, Bid, BidPolicy: 입찰·연장·마감 규칙
│   ├── model         BidConfirmationLedger: 묶음 확정 규칙
│   └── enumtype      AuctionStatus, BidStatus, BidFailureReason
└── infrastructure
    ├── messaging     Kafka 발행(outbox)과 소비
    ├── repository    JPA
    └── websocket     화면 전송
```

| 규칙 | 위치 |
|---|---|
| 접수할 수 있는 입찰인가 | `Auction.validatePendingBid` |
| 마감을 연장하는가 | `Auction.extendForConfirmedBid` |
| 마감할 수 있는가, 지연됐는가 | `Auction.isClosableAt`, `Auction.isCloseDelayedAt` |
| 보증금과 남은 결제 금액 | `BidPolicy`, `Bid.paymentAmount` |
| 결제 기한이 만료됐는가, 알릴 때인가 | `Auction.isPaymentExpiredAt`, `Auction.isPaymentReminderDueAt` |
| 제때 한 결제인가 | `Bid.isPaidInTime` |
| 낙찰을 잃으면 몰수 대상인가 | `Bid.loseWin`, `Bid.isForfeited` |
| 몰수한 보증금을 돌려주는가 | `Bid.returnForfeitedDeposit` |
| 경매를 취소할 수 있는가 | `Auction.cancel` |
| 실패 이유별 안내 문구 | `BidFailureReason` |

## 3. 상태

### 입찰 (`BidStatus`)

```mermaid
stateDiagram-v2
    [*] --> PENDING: 접수
    PENDING --> ACTIVE: 확정
    PENDING --> CANCELED: 실패
    ACTIVE --> OUTBID: 더 높은 입찰 확정
    ACTIVE --> FORFEITED: 낙찰 후 미결제·포기 (보증금 몰수)
    OUTBID --> INHERITED: 2위가 낙찰 승계
    INHERITED --> LAPSED: 2위 미결제·거절
```

- 한 경매에 `ACTIVE`는 최대 1건이고, 낙찰된 입찰도 `ACTIVE`로 남는다. 승계한 2위는 `INHERITED`다.
- `WINNING`, `PAYMENT_COMPLETED`는 정의만 있고 아직 쓰지 않는다.

### 경매 (`AuctionStatus`)

```mermaid
stateDiagram-v2
    [*] --> WAITING: 등록
    WAITING --> ONGOING: 시작 시각
    WAITING --> CANCELED: 판매자 취소 (시작 1시간 전까지)
    ONGOING --> PENDING_PAYMENT: 낙찰
    ONGOING --> FAILED: 입찰 없음
    PENDING_PAYMENT --> COMPLETED: 기한 안에 결제 완료
    PENDING_PAYMENT --> PENDING_PAYMENT: 2위 승계
    PENDING_PAYMENT --> FAILED: 2위 없음, 2위 미결제·거절
```

## 4. 단계별 동작

### 접수

경매 행을 잠그고 검사한다. 걸리면 입찰을 저장하지 않고 바로 거절한다.

| 거절 이유 | 코드 |
|---|---|
| 진행 중이 아니거나 마감 시각이 지남 | `AUCTION_NOT_ONGOING` |
| 판매자 본인 | `SELF_BID_NOT_ALLOWED` |
| 이미 최고 입찰자 | `HIGHEST_BIDDER_CANNOT_REBID` |
| 본인의 확인 중인 입찰이 있음 | `PENDING_BID_EXISTS` |
| 입찰 단위의 배수가 아님 | `BID_PRICE_UNIT_NOT_MET` |
| 첫 입찰이 시작가보다 낮음 | `BID_BELOW_START_PRICE` |
| 최고가 + 입찰 단위보다 낮음 | `BID_INCREMENT_NOT_MET` |

확인 중인 다른 사람의 입찰 가격은 보지 않는다. 돈 없이 높은 금액을 불러 다른 입찰을 막는 일을 피하기 위해서다.

### 보증금 (payment)

| 요청 | 처리 |
|---|---|
| 잡힌 보증금보다 크고 잔액이 충분함 | 이전 보증금 환불 후 새 보증금 차감 |
| 잡힌 보증금보다 크지 않음 | `AUCTION_DEPOSIT_NOT_HIGHER`로 거절 |
| 잔액 부족 | `INSUFFICIENT_WALLET_BALANCE`로 거절 |
| 이미 보증금이 잡힌 입찰의 재전달 | 바꾸지 않고 성공 응답 |

한 경매에 잡힌 보증금은 DB 제약(`uk_auction_deposit_auction_id_held`)으로도 1건만 허용한다.

### 확정

경매 행을 잠근 **뒤에** 입찰을 읽는다. 순서가 반대면 같은 결과가 두 번 왔을 때 이미 확정된 입찰을 취소할 수 있다.

- 최고가보다 높으면 `ACTIVE`로 바꾸고, 이전 `ACTIVE`는 `OUTBID`로 바꾼다.
- 더 높은 입찰의 결과가 먼저 도착했으면 `CANCELED`로 바꾸고 입찰자에게 알린다.
- 묶음 확정이 실패하면 건별 확정(`BidUpdateService`)으로 다시 처리한다.

### 마감

10초마다 마감 시각이 지난 경매를 찾아 **한 건씩 별도 트랜잭션으로** 처리한다.

| 상황 | 처리 |
|---|---|
| 확인 중인 입찰이 있음 | 마감을 미룸. 1분을 넘으면 `[관리자 확인 필요]` 경고 로그 |
| 최고 입찰이 있음 | `PENDING_PAYMENT`. 결제 기한을 처리 시각부터 24시간으로 저장하고, 보증금을 뺀 90%로 낙찰 발행 |
| 입찰이 없음 | `FAILED` |

연장은 입찰이 **확정될 때** 판단한다.

- 마감 30초 이내에 접수된 입찰이면 마감 시각에 10초를 더한다.
- 확인하는 동안 마감 시각이 지났으면 확정된 시각부터 10초로 한다.
- 횟수와 총시간에는 제한이 없다.

### 낙찰 후

| 상황 | 처리 |
|---|---|
| 기한 안에 결제 완료 | `COMPLETED`. `order.confirmed`의 `recipientId`(구매자)와 `paidAt`(승인 시각)으로 판단. `paidAt`이 없으면 `occurredAt`을 쓴다 |
| 기한을 넘긴 결제 | 주문 취소 요청 발행. 낙찰로 인정하지 않고 보증금도 돌려주지 않음 |
| 제때 결제했지만 낙찰을 잃은 뒤 도착 | 주문 취소를 요청하고, 1위면 보증금 환불도 한 번 요청. 스스로 포기한 1위의 보증금은 돌려주지 않음 |
| 낙찰을 잃어 취소된 주문을 제때 결제함 | order가 결제액을 환불하고 알려 오면 위와 같은 기준으로 보증금 환불 요청 |
| 기한 1시간 전 | 결제 안내를 한 번 발행 (1분마다 확인) |
| 기한 1분 뒤까지 결제 없음 | 1위는 몰수 요청 후 2위 승계 또는 유찰, 2위는 유찰 (10초마다 확인) |
| `POST /api/auctions/{id}/give-up` | 기한을 기다리지 않고 위와 같이 처리. 1위의 포기와 2위의 거절에 함께 씀 |
| `POST /api/auctions/{id}/cancel` | 판매자가 시작 1시간 전까지 취소 |

- 2위는 1위를 뺀 `OUTBID` 입찰 중 가장 높은 것이다.
- 2위 낙찰은 `auction.won`이 아니라 `auction.second-won`으로 보낸다. product가 `auction.won`마다 재고를 줄이기 때문이다.
- `payment_due_at`이 없는 경매(`V133` 이전 낙찰)는 만료·알림 대상이 아니고, 결제하면 완료된다.

## 5. 동시 입찰을 다루는 방법

| 문제 | 방법 |
|---|---|
| 같은 경매의 입찰 결과가 섞임 | Kafka 키를 `auctionId`로 해서 같은 경매는 한 파티션에서 순서대로 처리 |
| 접수·확정·마감이 겹침 | 세 작업 모두 경매 행을 비관적 락으로 잠금 |
| Queue가 길어짐 | 한 사람이 한 경매에서 확인 중인 입찰은 1건뿐이라 참여자 수를 넘지 않음. 최대 500건씩 묶어서 처리 |
| 최고 입찰자의 보증금이 풀림 | payment가 잡힌 보증금보다 크지 않은 요청을 거절 |
| DB 저장과 메시지 발행이 어긋남 | 보증금 요청과 낙찰은 outbox에 저장하고 커밋 뒤 발행 |
| 화면의 가격이 거꾸로 감 | WebSocket 전송 순서 보장(`setPreservePublishOrder`) |

확정에 낙관적 락을 쓰지 않는 이유: 확정하기 전에 payment가 이미 보증금을 옮긴다. 충돌로 확정을 포기하면 이전 입찰자가 보증금 없이 최고 입찰자로 남는다.

## 6. 메시지

| 토픽 | 방향 | 용도 |
|---|---|---|
| `auction.bid-fee.charge.requested` | auction → payment | 보증금 요청 (outbox) |
| `payment.bid-fee.charge.succeeded` | payment → auction | 보증금 성공 |
| `payment.bid-fee.charge.failed` | payment → auction | 보증금 거절과 이유 |
| `auction.bid-fee.refund.requested` | auction → payment | auction이 취소한 입찰의 환불 요청, 제때 결제했지만 낙찰을 잃은 1위의 환불 요청(이 경우만 outbox) |
| `auction.bid.outbid` | auction → notification | 밀린 입찰자 알림 |
| `auction.won` | auction → order, product, notification | 낙찰 (outbox) |
| `auction.second-won` | auction → order (notification 연동 필요) | 2위 승계와 결제 금액·기한 (outbox). order는 1위 주문을 취소 상태로 바꾸고 2위 주문을 만든다 |
| `auction.payment.reminder` | auction → (notification 연동 필요) | 기한 1시간 전 안내 (outbox) |
| `auction.bid-fee.forfeit.requested` | auction → (payment 연동 필요) | 보증금 몰수 요청 (outbox) |
| `auction.paid-order.cancel.requested` | auction → order | 낙찰로 인정할 수 없는 결제 완료 주문의 취소와 환불 요청 (outbox) |
| `auction.closed` | auction → notification | 판매자에게 낙찰·유찰 알림 |
| `order.confirmed` | order → auction | 결제 완료 후 경매 완료 처리 |
| `order.lost-win-payment-refunded` | order → auction | 낙찰을 잃어 취소된 주문의 기한 안 결제를 환불함 |
| `product.thumbnail-changed` | product → auction | 상품 썸네일 반영 |

| WebSocket 경로 | 받는 사람 | 내용 |
|---|---|---|
| `/topic/auctions/{auctionId}` | 경매를 보는 모두 | 새 최고가, 입찰자, 종료 시각 |
| `/topic/users/{bidderId}` | 입찰자 본인 | 입찰 실패 이유 |

WebSocket은 서버 메모리의 broker를 쓴다. auction 서버를 여러 대로 늘리면 확정을 처리한 서버에 접속한 사람만 받으므로, 그때는 서버 간 공유가 필요하다.

## 7. 전체 시퀀스

```mermaid
%%{init: {'theme': 'base', 'themeVariables': {'primaryTextColor': '#000000', 'noteBkgColor': '#ffffff', 'noteTextColor': '#000000'}}}%%
sequenceDiagram
autonumber
participant C as Client
participant AS as Auction Service
participant K as Kafka
participant PC as Payment Service
participant OC as Order Service
participant SC as Scheduler
rect rgb(237, 231, 246)
Note over C,PC: Auction Domain — 입찰 처리 (Kafka + Outbox 비동기 흐름)
C->>AS: 입찰 요청 (POST /auctions/{auctionId}/bids)
Note over AS: 경매 행 잠금 → validatePendingBid → Bid 저장 (status: PENDING)
Note over AS: Outbox에 BID_FEE_CHARGE_REQUESTED 저장 (수수료 10%)
AS-->>C: BidResponse 반환 (PENDING)
%% [설계 의도] Kafka + Outbox 사용 이유
%% 1. 동시 입찰 처리를 위해 입찰 저장과 수수료 차감을 비동기 분리
%% 2. Auction Service의 핵심 책임은 최고가 관리이므로 Payment Service와 느슨하게 연결
%% 3. 수수료 차감/환불 실패 시 DLQ 또는 보상 트랜잭션으로 복구
AS->>K: BID_FEE_CHARGE_REQUESTED 발행 (OutboxRelay, key=auctionId)
K-->>PC: 수수료 차감 요청 전달
Note over PC: 이미 잡힌 보증금보다 큰지, 잔액이 충분한지 확인
alt 차감 성공
    Note over PC: 이전 입찰자 보증금 환불 + 신규 입찰자 보증금 10% 차감 (한 트랜잭션)
    PC->>K: payment.bid-fee.charge.succeeded 발행
    K-->>AS: BidFeeChargeCompletedBatchConsumer 수신 (최대 500건 묶음)
    Note over AS: 경매 행 잠금 → 최고가 검증 → bid 활성화 (PENDING → ACTIVE)
    Note over AS: 최고가 갱신 (updateHighestPrice)
    alt 마감 30초 이내에 접수된 입찰
        Note over AS: 경매 잔여 시간 +10초 연장 (extendForConfirmedBid)
    end
    Note over AS: 이전 ACTIVE bid → OUTBID 처리
    AS->>K: AUCTION_BID_OUTBID 발행 (이전 입찰자 알림용, notification이 수신)
    AS-->>C: WebSocket 브로드캐스트 (/topic/auctions/{auctionId})
else 차감 실패
    PC->>K: payment.bid-fee.charge.failed 발행
    K-->>AS: BidFeeChargeFailedConsumer 수신
    Note over AS: bid CANCELED
    AS-->>C: WebSocket 실패 이유 안내 (/topic/users/{bidderId})
end
end

rect rgb(225, 215, 242)
Note over AS,SC: Auction Domain — 경매 종료
Note over SC: AuctionSchedulerService.endExpiredAuctions (10초 주기)
SC->>AS: 만료된 경매 종료 처리 (findEndableIds + 경매별 비관락)
Note over AS: PENDING bid가 있으면 결과가 올 때까지 마감을 미룸 (1분 초과 시 경고 로그)
alt ACTIVE bid 존재
    Note over AS: status → PENDING_PAYMENT, 결제 기한 저장
    AS->>K: AUCTION_WON 발행 (productId, sellerId, finalPrice, orderPrice, paymentDueAt, 낙찰자)
    AS->>K: AUCTION_CLOSED_SOLD 발행
else ACTIVE bid 없음
    Note over AS: status → FAILED (유찰)
    AS->>K: AUCTION_CLOSED_UNSOLD 발행
end
end

rect rgb(220, 245, 220)
Note over C,AS: Order & Payment Domain — 결제 처리
K-->>OC: AUCTION_WON 전달 (orderPrice = 최고가 − 수수료)
Note over OC: Order 생성 (상태: PENDING_PAYMENT)
C->>OC: 결제 요청 (orderId 기반)
OC->>PC: 결제 처리 위임
Note over PC: 예치금 또는 PG 결제 처리
PC-->>OC: 결제 결과 전달
OC->>K: order.confirmed 발행 (auctionId 포함)
K-->>AS: OrderConfirmedConsumer 수신
Note over AS: 기한 안의 결제면 PENDING_PAYMENT → COMPLETED, 아니면 주문 취소 요청
end

rect rgb(219, 234, 254)
Note over OC,K: Delivery — 배송 시작
K-->>OC: order.confirmed 전달
Note over OC: 배송 시작
end
```

## 8. 부하 테스트

30명이 WebSocket으로 최고가를 보면서 입찰하고 마감까지 진행한 뒤, DB 불변식 7개를 검사한다.

```bash
# auction, payment 실행 후
bash auction/k6/local/live-auction.sh                                        # 쉬지 않고 입찰
THINK_MIN_MS=2000 THINK_MAX_MS=5000 bash auction/k6/local/live-auction.sh    # 2~5초 간격
```

2027-01-02 로컬 측정값(각 1회, 2분):

| 항목 | 쉬지 않고 입찰 | 2~5초 간격 |
|---|---|---|
| 접수 | 9,234건 | 977건 |
| 확정 비율 | 23% | 79% |
| 입찰부터 확정 표시까지 (중앙값 / 99%) | 173 / 348ms | 72 / 93ms |
| 동시에 확인 중인 입찰 | 최대 30건 | 최대 5건 |
| 서버 오류, 불변식 위반 | 0건 | 0건 |

2~5초 간격은 확정을 비관적 락으로 바꾸기 전에 잰 값이다.

## 9. 아직 구현하지 않은 것

- payment: 보증금 몰수 처리
- order: 주문 취소와 낙찰 포기 연결 (결제 기한 저장, 기한 후 결제 거절, 기한 안 재결제, 2위 주문 생성, 승계·유찰 시 미결제 주문 취소는 구현됨)
- notification: 2위 승계와 기한 1시간 전 안내 발송
- 낙찰 메시지의 결제 금액과 기한 표시
