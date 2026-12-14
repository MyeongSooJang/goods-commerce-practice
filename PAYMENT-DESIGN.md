# payment 설계안 (애그리거트 지도, 결제·환불)

- 작성: 2026-12-14. 근거 분석은 `PAYMENT-BEHAVIOR-MAP.md`, 결정 기록과 작업 순서는 `PLAN.md`.
- 범위: 주문 결제(지갑·카드, 나중에 혼합), 충전의 PG 부분, 구매확정, 환불(구매자 취소·판매자 반품). 지갑·출금·에스크로 필드는 PLAN.md에 이미 정해진 대로 쓴다.
- 지금 있는 테이블에서 출발하지 않고, 행동에 필요한 기록에서 출발했다. 지금과 달라지는 점은 5장에 모았다.

---

## 0. 애그리거트 지도 (payment 전체, DDD)

### 0-1. 용어를 이 문서에서는 이렇게 쓴다
- **애그리거트**: 함께 바뀌어야 하고 함께 규칙을 지켜야 하는 객체 묶음. 바깥에서는 **루트**만 통해 바꾼다. 예: 결제 영수증의 수단 줄은 영수증(`OrderPayment`)을 통해서만 바뀐다.
- **저장소는 루트에만** 둔다. 안쪽 조각은 루트와 함께 저장·조회된다.
- **애그리거트끼리는 ID로만** 가리킨다. 다른 애그리거트 객체를 필드로 들고 있지 않는다.

### 0-2. 지금 구조의 문제
- payment의 엔티티 14개가 모두 각자 저장소를 갖고, JPA 연관관계가 하나도 없다. 결제 배분(`OrderPaymentAllocationRepository`), 환불 항목(`PaymentRefundItemRepository`), 환불 배분(`PaymentRefundAllocationRepository`)처럼 **안쪽 조각까지 저장소가 따로** 있다.
- 그래서 "영수증 합계 = 수단 줄 합계", "환불 총액 = 항목 합계" 같은 규칙을 지킬 객체가 없다. Service가 조각을 하나씩 만들고 저장하며 맞춘다. 이것이 Service가 비대해진 가장 큰 원인이다.

### 0-3. 애그리거트

| 애그리거트 (루트) | 안쪽 조각 | 값 객체 | 지키는 규칙 | 행동 |
|---|---|---|---|---|
| **지갑** `Wallet` | (원장은 아래 설명) | `Money` | 잔액 ≥ 0, 변경마다 원장 한 줄 | 충전·결제·환불·정산 입금·보증금 잡기/반환·출금·출금 환급 |
| **충전** `Charge` | - | `Money`, `TossApproval` | PENDING에서만 변경, Toss 응답 = 요청 | 요청·승인·실패·리다이렉트 실패 |
| **출금 요청** `WithdrawRequest` | - | `Money`, `BankAccount`, `ProtectedBankAccount` | 최소 금액·수수료(`WithdrawPolicy`), 처리 중에서만 완료/실패 | 요청·완료·실패 |
| **결제 영수증** `OrderPayment` | 수단 줄 `OrderPaymentAllocation` | `Money`, `PaymentLines`, `RefundPlan` | 수단 줄 합계 = 총액, 수단별 환불 가능 금액 0~낸 금액 | 결제 기록·환불 계획(카드 먼저)·환불 반영·구매자 확인 |
| **카드 결제** `CardPayment` | 취소 `CardCancel` | `Money`, `TossApproval` | 취소 합계 ≤ 승인 금액, 승인된 것만 취소 | 요청·승인·실패·취소 |
| **판매자 몫** `Escrow` | - | `Money` | 0 ≤ 남은 금액 ≤ 원금, 변경은 HELD에서만 | 보관·풀기·줄이기 |
| **환불 영수증** `PaymentRefund` | 항목 `PaymentRefundItem`, 수단 줄 `PaymentRefundAllocation` | `Money`, `RefundPlan` | 총액 = 항목 합계, 취소 요청당 하나, 카드면 사유 필수 | 시작·성공·실패 |
| **경매 보증금** `AuctionDeposit` | - | `Money` | 경매당 HELD 하나, HELD에서만 반환 | 잡기·반환 |
| (기술) `OutboxEvent` | - | - | 5번 실패하면 FAILED | 발행 표시·재시도 |

**원장(`WalletTransaction`)은 지갑 애그리거트가 만들지만 따로 저장한다.** 지갑 하나에 원장이 끝없이 쌓이므로 지갑을 불러올 때마다 원장 전체를 불러올 수 없다. 원장은 한 번 쓰면 바뀌지 않는 기록이라 따로 저장해도 규칙이 깨지지 않는다. 지금 구조(PR #8) 그대로다.

### 0-4. 애그리거트가 아닌 것
| 이름 | 종류 | 왜 |
|---|---|---|
| `OrderEscrows` | 일급 컬렉션 | 한 주문의 여러 `Escrow`를 함께 봐야 하는 판단(모두 HELD인가, 이 주문의 것인가)을 담는다. 저장하지 않는다 |
| `AuctionDepositLedger` | 일급 컬렉션 | 입찰 묶음을 순서대로 처리하는 규칙. 저장하지 않는다 |
| `PaymentLines`, `RefundPlan`, `TossApproval`, `Money`, `BankAccount` | 값 객체 | 값만 갖고 바뀌지 않는다 |
| `WithdrawPolicy`, 반품 배송비 정책 | 정책 객체 | 규칙(금액·수수료)만 갖는다 |
| 정산 지급 | Service | 지갑에 입금하라고 시키는 것뿐이라 자기 상태가 없다. 지갑 애그리거트의 행동(`depositSettlement`)을 부른다 |

### 0-5. 애그리거트 사이 관계 (ID로만)
```
OrderPayment ──order_id──▶ (order 서비스의 주문)
  └ 수단 줄 ──wallet_transaction_id──▶ WalletTransaction
           ──card_payment_id──────▶ CardPayment
Escrow ──order_id, order_item_id──▶ (order 서비스의 주문 항목)
PaymentRefund ──order_id──▶ OrderPayment(같은 주문)
  └ 수단 줄 ──card_cancel_id──▶ CardCancel / ──wallet_transaction_id──▶ WalletTransaction
WalletTransaction ──reference_id──▶ 원인(주문, 환불, 충전, 출금 요청, 정산, 보증금)
```

### 0-6. 한 트랜잭션에서 여러 애그리거트를 바꾸는 것
DDD 원칙은 "한 트랜잭션에 애그리거트 하나"지만, payment는 한 DB 안에서 돈이 같이 움직여야 한다. 예를 들어 지갑 결제는 지갑, 결제 영수증, 에스크로가 한 번에 바뀌어야 한다. 그래서 **같은 서비스 안에서는 한 트랜잭션에 여러 애그리거트를 바꾸는 것을 허용**한다. 대신 다음 두 가지를 지킨다.
- 각 애그리거트의 규칙은 그 애그리거트가 지킨다. Service는 순서대로 시키기만 한다.
- 여러 애그리거트를 잠글 때는 정해진 순서로 잠근다(주문 단위 잠금 → 지갑, 지갑끼리는 회원 ID 순서).

서비스 밖(order, settlement, auction)과는 이벤트나 API로만 주고받는다.

### 0-7. 구현에서 바뀌는 것
- 안쪽 조각의 저장소(`OrderPaymentAllocationRepository`, `PaymentRefundItemRepository`, `PaymentRefundAllocationRepository`)를 없애고, 루트가 `@OneToMany(cascade, orphanRemoval)`로 함께 저장한다. `CardCancel`도 `CardPayment` 안에 둔다.
- 루트 밖에서 안쪽 조각을 직접 만들거나 바꾸지 않는다. 예: `OrderPaymentAllocation.walletAllocation(...)`을 Service가 부르지 않고 `OrderPayment.paidByWallet(...)`이 만든다.
- 패키지는 지금처럼 계층별(`domain/entity`, `domain/model`, ...)로 둔다. 다른 모듈과 같은 구조를 유지하고, 애그리거트별 패키지 분리는 하지 않는다.

---

## 1. 영수증으로 보는 네 가지 기록

마트에서 5만 원어치를 **상품권 3만 + 카드 2만**으로 샀다가 한 상품을 환불한다고 하자. 직원은 영수증을 보고 "카드 먼저 취소하고 나머지는 상품권으로" 돌려준다. payment에 필요한 기록도 이것뿐이다.

| 기록 | 영수증 비유 | 객체 | 왜 필요한가 |
|---|---|---|---|
| 결제 영수증 | "5만 원: 카드 2만, 상품권 3만, 지금까지 환불 0" | `OrderPayment` + 결제 수단 줄 | 환불할 때 어디로 얼마를 돌려줄지 정하는 근거 |
| 실제 돈 이동 | 카드 전표, 상품권 사용 내역 | 지갑: `WalletTransaction`<br>카드: `CardPayment`, `CardCancel` | 돈이 실제로 빠지고 들어온 증거. 문의 대응, Toss 정산 대조 |
| 판매자 몫 | "이 상품 대금은 S1 판매자 것" | `Escrow` | 구매확정 때 누구에게 정산할지, 환불 재원의 한도 |
| 환불 영수증 | "B 상품 2만 원 환불: 카드 2만" | `PaymentRefund` + 항목 + 수단 줄 | 같은 환불을 두 번 하지 않기, 환불 이력 |

**두 축을 나눈다.** 결제 영수증은 "돈이 어디서 왔나(수단)"만 알고, 에스크로는 "누구 몫인가(판매자)"만 안다. 환불 금액은 품목(에스크로)이 정하고, 어느 수단으로 돌려줄지는 결제 영수증이 정한다.

---

## 2. 객체

### 2-1. 결제 영수증: `OrderPayment` (애그리거트 루트)

| 필드 | 뜻 |
|---|---|
| `id`, `order_id`(주문당 하나, UNIQUE), `buyer_member_id` | 누구의 어느 주문인가 |
| `total_amount` | 총 결제 금액 |
| `status` | `PAID` / `PARTIALLY_REFUNDED` / `REFUNDED` |
| `paid_at` | 결제 시각 |
| 결제 수단 줄 목록 (`order_payment_allocation`) | 아래 |

**결제 수단 줄** (`order_payment_allocation`, 수단마다 한 줄)

| 필드 | 뜻 |
|---|---|
| `method` | `WALLET` / `CARD` |
| `amount` | 이 수단으로 낸 금액 |
| `refundable_amount` | 이 수단으로 아직 돌려줄 수 있는 금액 (처음엔 `amount`) |
| `wallet_transaction_id` 또는 `card_payment_id` | 실제 돈 이동 기록 |

**하는 일**
- `OrderPayment.paidByWallet(...)`, `paidByCard(...)`: 생성. "수단 줄 합계 = 총액 = 결제 항목 합계"를 스스로 검사한다. 혼합 결제가 생기면 `paid(..., 수단 줄 목록)`을 더한다.
- `paymentMethod()`: 수단 줄을 보고 계산한다. 한 줄이면 그 수단, 두 줄이면 `MIXED`. 따로 저장하지 않는다(저장하면 수단 줄과 어긋날 수 있다).
- `planRefund(Money amount)`: **카드 먼저** 규칙으로 "카드 얼마, 지갑 얼마"를 계산해 돌려준다. 상태는 바꾸지 않는다.
- `applyRefund(RefundPlan plan)`: 수단 줄의 `refundable_amount`를 줄이고 상태를 바꾼다(남은 합계 0이면 `REFUNDED`, 아니면 `PARTIALLY_REFUNDED`).
- `validateBuyer(buyerId)`: 구매자 확인.

**불변식**: 수단 줄 합계 = 총액. `0 ≤ refundable_amount ≤ amount`. 각 수단은 자기가 낸 금액까지만 돌려받는다.

### 2-2. 결제 항목: `PaymentLines` (값 객체, 저장하지 않음)

order가 보내는 (주문 항목, 판매자, 금액) 목록.
- 검증: 비어 있지 않음, 주문 항목 중복 없음, 판매자 필수, 금액 > 0. 지금 세 곳에 흩어진 검증을 한 곳으로.
- `total()`: 합계.
- `holdEscrows(orderId, now)`: 항목마다 `Escrow`를 만든다.

### 2-3. 실제 돈 이동

**지갑**: `Wallet`, `WalletTransaction`. 이미 있는 그대로(이름만 PLAN.md W2대로 변경).

**카드 결제 한 건**: `CardPayment` (지금 `CardTransaction`의 결제 줄을 대신함)

| 필드 | 뜻 |
|---|---|
| `id`, `order_id`, `payment_key` | 어느 주문의 어느 Toss 결제인가 |
| `amount` | 승인 금액 |
| `cancelable_amount` | 아직 취소할 수 있는 금액 (처음엔 `amount`) |
| `status` | `PENDING` / `APPROVED` / `FAILED` |
| `failure_reason`, `requested_at`, `approved_at` | 기록 |

하는 일: `request(...)`(PENDING 생성), `approve(TossApproval, now)`, `fail(reason, now)`, `cancel(Money, refundId, canceledAt)` → `CardCancel`을 돌려주고 `cancelable_amount`를 줄인다(남은 금액 이하만).

주문 항목마다 줄을 쪼개지 않는다. Toss 결제 한 건이 한 줄이다.

**카드 취소 한 건**: `CardCancel`

| 필드 | 뜻 |
|---|---|
| `id`, `card_payment_id`, `refund_id` | 어느 카드 결제를 어느 환불로 취소했나 |
| `amount`, `canceled_at` | 얼마를 언제 |

**Toss 응답**: `TossApproval` (값 객체, 충전과 공유). paymentKey, 주문 ID, 금액, 결제수단, 승인 시각, 은행 코드. "내가 요청한 주문 ID·금액과 같은가"를 확인한다. 허용 결제수단은 `Charge`(계좌이체)와 `CardPayment`(카드·간편결제)가 각자 확인한다.

### 2-4. 판매자 몫: `Escrow`, `OrderEscrows`

PLAN.md '에스크로 설계' 그대로. `OrderEscrows`(한 주문의 항목별 에스크로 묶음)가 하는 일:
- `release(orderItemIds, now)`: 구매확정된 항목만 푼다(D1).
- `validateRefundable(항목별 금액)`: 환불할 항목이 모두 HELD이고 남은 금액 이하인지 확인한다(바꾸지 않음).
- `refund(항목별 금액)`: 항목별로 줄인다.
- `validateSeller(sellerId)`: 판매자 반품일 때 판매자 확인.

### 2-5. 환불 영수증: `PaymentRefund` (애그리거트 루트)

| 필드 | 뜻 |
|---|---|
| `id`, `order_cancel_request_id`(UNIQUE), `order_id` | 어느 취소 요청인가 (같은 요청은 한 번만) |
| `refund_type`, `reason` | order가 보낸 그대로 |
| `total_amount` | 환불 총액 |
| `status` | `PROCESSING` / `SUCCEEDED` / `FAILED` |
| `failure_reason`, `created_at`, `completed_at` | 기록 |
| 항목 목록 (`payment_refund_item`) | 주문 항목별 환불 금액. 상태 없음 |
| 수단 줄 목록 (`payment_refund_allocation`) | 카드 얼마(→ `card_cancel_id`), 지갑 얼마(→ `wallet_transaction_id`) |

하는 일:
- `PaymentRefund.start(...)`: 항목과 환불 계획(`RefundPlan`)을 받아 PROCESSING으로 생성. 총액 = 항목 합계, 카드가 포함되면 사유 필수.
- `succeed(cardCancel, walletTransaction, now)`: 수단 줄을 채우고 SUCCEEDED.
- `fail(reason, now)`: FAILED. 같은 취소 요청 ID로 다시 오면 FAILED 환불을 다시 처리할 수 있다.

**반품 배송비**: 판매자 반품이면 항목 금액에서 배송비 정책 객체가 배송비를 먼저 뺀다. 기준(요청당/항목당/주문당)은 정책 결정 보류(T10).

---

## 3. 흐름

PG를 부르는 흐름은 PLAN.md D3대로 **① 의도 커밋 → ② 트랜잭션 없이 Toss 호출 → ③ 결과 커밋**. PG를 부르지 않는 흐름은 트랜잭션 하나.

### 3-1. 지갑 결제 (트랜잭션 하나)
1. 같은 주문의 `OrderPayment`가 있으면 돈을 움직이지 않고 기존 결과를 돌려준다(멱등).
2. `PaymentLines` 검증, 구매자 지갑 잠금 조회.
3. `wallet.payOrder(total)` → `WalletTransaction`.
4. `OrderPayment.paidByWallet(...)`, `lines.holdEscrows(...)`.
5. 저장, 결과 통지(outbox). 모두 같은 트랜잭션.

### 3-2. 카드 결제
- (트랜잭션 밖) 같은 주문의 `OrderPayment`가 있으면 기존 결과를 돌려준다. order에 주문 금액·항목 검증을 요청한다.
- ① `CardPayment.request(...)` PENDING 커밋.
- ② Toss 승인.
- ③ 성공: `cardPayment.approve(TossApproval)`, `OrderPayment.paidByCard(...)`, 에스크로, 결과 통지(outbox)를 한 트랜잭션으로 커밋. 실패: `cardPayment.fail(...)`, 실패 통지.
- Toss는 승인했는데 ③이 실패하면 Toss 취소로 보상한다. ②와 ③ 사이에 서버가 죽어 PENDING이 남으면 복구 잡이 Toss 조회로 ③을 마무리한다.

충전도 같은 세 단계다(`CardPayment` 대신 `Charge`, 성공 시 `wallet.charge`).

### 3-3. 구매확정
order가 확정된 주문 항목 ID 목록을 보내면(D1) `OrderEscrows.release(...)`, 풀린 에스크로마다 정산 후보 통지(outbox). 트랜잭션 하나.

환불과 겹치지 않게, 풀기도 같은 주문 단위 잠금을 잡는다. 그 주문에 처리 중(PROCESSING) 환불이 있으면 풀지 않고 실패시켜 Kafka 재시도로 다시 받는다. 환불 ①에서 확인한 에스크로가 ③ 전에 풀려 버리면, 카드 취소는 됐는데 에스크로를 줄일 수 없게 되기 때문이다.

### 3-4. 환불 (구매자 취소, 판매자 반품)
- ① 트랜잭션 1
  1. 주문 단위 잠금(그 주문의 에스크로를 잠금 조회).
  2. 같은 취소 요청 ID가 SUCCEEDED면 기존 결과 반환, PROCESSING이면 진행 중 응답.
  3. **같은 주문에 처리 중(PROCESSING) 환불이 있으면 거절**한다. 한 주문의 환불은 한 번에 하나씩.
  4. 항목별 환불 금액을 정한다(판매자 반품이면 배송비 정책 적용).
  5. `orderEscrows.validateRefundable(...)`, `orderPayment.validateBuyer(...)`.
  6. `plan = orderPayment.planRefund(total)`(카드 먼저).
  7. `PaymentRefund.start(..., plan)` PROCESSING 커밋. **돈과 에스크로는 아직 바꾸지 않는다.**
- ② 계획에 카드 몫이 있으면 Toss 부분 취소(멱등키 = 환불 ID). 카드 몫이 없으면 건너뛴다.
- ③ 트랜잭션 2
  - 성공: 주문 잠금 → `orderEscrows.refund(...)`, `orderPayment.applyRefund(plan)`, `cardPayment.cancel(...)` → `CardCancel`, `wallet.refundOrder(지갑 몫)` → `WalletTransaction`, `refund.succeed(...)`를 한 트랜잭션으로 커밋.
  - Toss 취소 실패: `refund.fail(...)`. 돈도 에스크로도 바뀐 적이 없으니 되돌릴 것이 없다.
  - Toss 취소는 됐는데 ③이 실패하면: 카드 취소는 되돌릴 수 없으므로 **앞으로 완료**한다. 환불이 PROCESSING으로 남아 있으니 복구 잡이 ③을 다시 실행한다(②는 멱등키로 다시 불러도 안전).

이렇게 하면 지금의 "검증이 돈 이동 뒤에 있어 부분 커밋되는 문제"(P2)와 "판매자 반품의 옛 금액 계산"(P12)이 구조적으로 사라진다. 검증은 ①에서, 돈과 에스크로 변경은 ③에서 한 번에 하고, 처리 중 환불이 하나뿐이라 ①과 ③ 사이에 다른 환불이 끼어들지 않는다.

---

## 4. 예시로 따라가기

주문 5만 원: 항목 A 22,000(판매자 S1), B 28,000(판매자 S2). 혼합 결제로 지갑 3만 + 카드 2만(혼합 결제 API는 나중에 만들지만 구조는 이 경우를 기준으로 한다).

**결제 직후**
```
OrderPayment   총 50,000  PAID
  수단 줄      CARD   20,000  환불 가능 20,000 → CardPayment(cancelable 20,000)
               WALLET 30,000  환불 가능 30,000 → WalletTransaction(-30,000)
Escrow         A 22,000 S1 HELD / B 28,000 S2 HELD
```

**A 취소 (22,000)**
- ① 계획: 카드 먼저 → 카드 20,000 + 지갑 2,000. 환불 PROCESSING.
- ② Toss에 20,000 부분 취소.
- ③ 결과:
```
OrderPayment   PARTIALLY_REFUNDED
  수단 줄      CARD   환불 가능 0       → CardPayment(cancelable 0) + CardCancel(20,000)
               WALLET 환불 가능 28,000  → WalletTransaction(+2,000)
Escrow         A 0 REFUNDED / B 28,000 HELD
PaymentRefund  SUCCEEDED, 항목 A 22,000, 수단 줄 CARD 20,000 + WALLET 2,000
```

**B 구매확정**
```
Escrow         B RELEASED → settlement에 S2 몫 28,000 정산 후보
```
B는 풀렸으므로 이후 B 환불은 거절된다(환불은 HELD에서만).

**만약 B를 확정 대신 반품했다면 (배송비 기준은 보류)**
- 환불 금액 = 28,000 − 배송비. 계획은 카드 몫이 0이라 전부 지갑. ②를 건너뛰고 ①③만 한다.

**카드로만 결제한 주문이면**
- 수단 줄이 CARD 한 줄뿐이라 `paymentMethod()` = `CARD`이고, 모든 환불이 카드 부분 취소가 된다. 지갑으로만 결제했으면 반대다. 같은 코드로 처리된다.

---

## 5. 지금과 달라지는 것

| 지금 | 바뀜 |
|---|---|
| `order_payment.payment_method` | 삭제, 수단 줄에서 계산 |
| `order_payment.payment_status`의 `REQUESTED`, `FAILED` | 삭제 (`PAID`/`PARTIALLY_REFUNDED`/`REFUNDED`) |
| `order_payment_allocation` | `refundable_amount` 추가, `card_transaction_group_id` → `card_payment_id` |
| `card_transaction` (주문 항목마다 결제·취소 줄) | `card_payment`(Toss 결제 한 건) + `card_cancel`(취소 한 건)로 나눔. 읽지 않던 필드(`cancel_scope`, `reason`, `failure_code`, 항목 참조) 삭제 |
| `payment_refund.payment_method`, `REQUESTED` 상태 | 삭제. 수단은 환불 수단 줄에서, 처음 상태는 PROCESSING |
| `payment_refund_item`의 상태·실패 사유 | 삭제(실패 사유는 환불에) |
| `payment_refund_allocation.card_cancel_transaction_group_id` | `card_cancel_id` |
| 환불 수단 판단(카드 거래 개수로 추측), MIXED 분할 코드 | `OrderPayment.planRefund`로 대체 |
| 결제 항목 검증 3곳, 결제 기록 생성 2곳 | `PaymentLines`, `OrderPayment.paidBy...`로 한 곳씩 |
| `escrow_transaction`, 환불 완료 통지 두 경로 | 삭제(이미 결정) |

기존 `card_transaction` 데이터를 새 테이블로 옮기는 방식은 운영 데이터 양을 보고 카드 작업 때 정한다(D7).

---

## 6. 아직 열린 것
- 반품 배송비 기준과 남는 금액 처리(T10, 정책).
- 혼합 결제의 결제 흐름 자체(지갑 차감과 카드 승인의 순서, 한쪽 실패 시 처리). 결제 API를 만들 때 설계한다. 이 설계안은 그때 `OrderPayment.paid(...)`만 더하면 되게 해 두었다.
- 소수 금액 방침(`Money`).
