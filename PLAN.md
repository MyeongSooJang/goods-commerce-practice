# 도메인 리팩터링 계획

목표: 비즈니스 판단은 도메인(엔티티, 값 객체, 정책 객체)이 하고, Service는 조회 → 도메인 호출 → 저장/발행만 하는 구조로 모듈을 하나씩 정리한다.

- 진행 절차: `oop-principles` 스킬의 `references/refactoring-workflow.md` (행동 지도 → 설계 → Service 스캔 → 하나씩 옮기기 → 검증 → 이유별 커밋)
- 코드 규칙: `.claude/rules/java-oop.md`, `.claude/rules/method-naming.md`
- 설계 결정(책임, 상태와 전이, 불변식, 행동)은 사람이 정하고, 도메인 하나에 PR 하나를 원칙으로 한다.

## 순서를 정한 기준

1. 돈이 흐르는 경로부터 정리한다 (버그 비용이 가장 크다).
2. 다른 도메인이 기대는 안쪽 도메인부터 정리한다.
3. 여러 서비스가 함께 바뀌는 계약(금액 타입 등)은 각 모듈 정리가 끝난 뒤 맞춘다.
4. 맥락이 이어지도록 진행 중인 모듈(payment)을 먼저 마무리한다.

## 시작 시점 수치 (2026-12-11)

| 모듈 | Service 줄 수 | getter 판단 | Service의 `throw` | 로직이 있는 consumer | 250줄 넘는 Service |
|---|---|---|---|---|---|
| payment | 2,851 | 13 | 113 | 1 | `PaymentRefundService`(930), `CardPaymentConfirmService`(289), `PaymentSearchService`(256) |
| member | 2,543 | 22 | 91 | - | `AccountVerificationService`(448), `KakaoOAuthService`(334), `MemberService`(320), `AuthService`(273) |
| order | 1,281 | 10 | 18 | - | - |
| ai | 1,138 | 2 | 19 | 1 | - |
| settlement | 1,069 | 10 | 33 | - | `SettlementPayoutService`(396), `MonthlySettlementService`(283) |
| product | 865 | 4 | 7 | 3 | - |
| notification | 715 | 1 | 21 | - | `NotificationService`(618) |
| auction | 401 | 3 | 1 | 4 | - |
| cart | 197 | 0 | 2 | - | - |

getter 판단·`throw`는 grep 후보 개수라 오탐이 섞여 있다. "로직이 있는 consumer"는 Kafka consumer가 Repository를 직접 다루는 곳이다(outbox 발행 클래스 제외).

## 완료

- [x] payment 지갑 — PR #8: `Money`, 잔액 변경과 원장 기록을 `Wallet` 행동으로 묶음 (V108, V109)
- [x] payment 출금 — PR #8, #9: 출금 정책·상태 전이를 도메인으로, 관리자 완료·실패 API, `REQUESTED` 제거, `BankAccount`, 탈퇴 검사 `exists` 조회 (V110, V111)
- [x] 리팩터링 규칙·절차 문서화 — PR #10

## 0단계: 시작 전 확인

- [ ] 로컬 인프라로 V111 마이그레이션(`./gradlew :db-migration:bootRun`)과 payment 기동(새 `exists` 쿼리) 확인
- [ ] 소수 금액 방침 결정: 상품 가격·입찰가 입력에서 소수를 막을지(`@Digits(fraction = 0)`). order·auction·product에 금액 값 객체를 도입하기 전에 정한다

## 1단계: payment 마무리

근거와 file:line, 도메인별 행동 → 역할 → 객체 분석은 `PAYMENT-BEHAVIOR-MAP.md`(2026-12-13). 아래 ID(P·N·D·T·W·E·C·K·O·R·A·S·X)는 그 문서의 번호다. 실행·DB로 재현한 것은 없으므로 각 버그는 고치기 전에 테스트로 먼저 재현한다.

### 1-0. 리팩터링 전: 안전망과 돈이 어긋나는 문제 (우선순위순)

- [ ] T1 돈이 움직이는 쓰기 진입점 7개에 특성 테스트(`/card/confirm`, `/cancellations`, `/seller/refunds/confirm`, `/charge/fail`, 구매확정·보증금 반환·정산 지급 consumer)
- [ ] T2 내부용 API가 로그인 사용자에게 열려 있음: `/orders`, `/cancellations`, `/auctions/bid-fees`가 body의 회원 ID를 믿는다. 판매자 반품 API를 직접 다건으로 부르면 에스크로 차감 없이 구매자 지갑 입금만 커밋된다 (P6, N1 → D4). 서비스 사이 호출 전용 API(`/orders`, `/cancellations`, `/seller/refunds/confirm`)를 `/internal/payments/...`로 옮기고, 호출자 없는 `/auctions/bid-fees`는 D12 확인 후 삭제한다. 순서: payment에 새 경로 추가(옛 경로 유지) → order Feign 경로 변경 배포 → payment 옛 경로 삭제
- [ ] T3 환불 검증이 돈 이동 뒤에 있고, 실패해도 그때까지 한 지갑 입금·Toss 취소가 커밋된다 (P2 → D3)
- [ ] T4 구매확정 경로(원인 order): 7일 자동 확정은 이벤트를 안 보내 에스크로가 풀리지 않고, 수동 확정은 반품 중 항목의 에스크로까지 푼다 (P1, N2 → D1). 순서: payment가 항목 ID 목록이 있는 이벤트와 없는 이벤트를 모두 받게 배포 → order가 자동 확정에서도 이벤트를 보내고 항목 ID 목록을 담게 배포 → payment의 옛 형식 처리 삭제
- [ ] T5 지갑을 잠금 없이 바꾸는 4곳 (P4 → D2). `ConfirmChargeService`의 `findByWalletId`도 잠금 조회로
- [ ] T6 에스크로 잠금: 풀기 조회에 잠금 없음, 판매자 반품은 잠금 전에 읽은 엔티티로 계산해 다른 환불 차감을 덮어씀 (P11, P12)
- [ ] T7 PG: 승인 실패 기록이 롤백됨, 승인 뒤 내부 실패에 보상 없음, 지갑 결제된 주문에 카드 승인 시 이중 결제, 카드 결과 이벤트가 outbox 없이 커밋 전 발행 (P7, N3, P8 → D3)
- [ ] T8 Toss 취소 멱등키가 결제마다 고정이라 두 번째 부분취소가 실제 취소 없이 성공 처리될 수 있음 (P5)
- [ ] T9 주문 결제 성공 통지가 실패하면 지갑 차감 뒤 FAILED가 통지됨 (N4)
- [ ] T10 반품 배송비 6,000원이 반품 항목마다 공제되고, 남는 금액이 HELD로 남아 정산·탈퇴 검사를 막음 (P19)
- [ ] 그 밖의 버그 의심: P9(충전 동시 확정), P10(정산 지급 중복 방지 DB 제약 없음), P14(회원가입·구매확정 리스너 DLQ 없음), P15(FAILED outbox 복구 경로 없음), P16(중복 결제 통지 불일치)

### 1-1. 정할 것

- [x] D1 구매확정 경로(2026-12-13): 구매확정은 order가 가진 사실이므로 order가 알린다. 자동 확정 스케줄러도 `order.purchase-confirmed`를 `AUTO`로 보내고, 이벤트에 확정된 주문 항목 ID 목록을 담는다(반품 중 항목은 order가 뺀다). payment는 받은 항목의 에스크로만 푼다. payment가 7일을 직접 세지 않는다(order 규칙 복제, 반품 상태를 모름)
- [x] D2 지갑 동시성(2026-12-13): 비관적 락(`findByMemberIdForUpdate`)으로 통일. 본인 외에도 정산 지급·환불 입금·경매 보증금 반환처럼 다른 경로가 같은 지갑을 바꾸기 때문이다. 한 트랜잭션에서 지갑 둘을 잠글 때는 회원 ID 순서로 잠근다(배치 경로 방식). 건별 보증금 경로는 "이전 입찰자 → 새 입찰자" 순서라 데드락 가능 → A1에서 `Ledger`로 합치며 해결
- [x] D3 PG 호출과 트랜잭션(2026-12-13): 의도 커밋 → PG 호출 → 결과 커밋. 아래 'PG 호출과 트랜잭션 설계'
- [x] D4 내부용 API(2026-12-13): 서비스 사이 호출 전용 API는 `/internal/payments/...`로 옮긴다. 게이트웨이에 `/internal/**` 라우팅이 없어 바깥에서 닿지 않는다(member의 `/internal/payments/sellers/{id}/withdrawal-summary`와 같은 방식). 사용자가 직접 부르는 API(`/charge`, `/confirm` 등)는 `@CurrentMember`로 본인 확인을 한다
- [x] D5 혼합 결제 유지(2026-12-13). 주문 전체를 금액으로 나누는 방식, 부분 환불은 지갑 먼저. 결제 API는 나중에 만들고 이번에는 구조만 준비한다. 아래 '결제 수단과 환불 설계'
- [ ] D6 `OrderPayment`가 누적 환불액을 컬럼으로 가질지, 순서만 고칠지
- [ ] D7 카드 남은 취소 가능 금액: D5로 카드 결제의 단위가 주문 항목이 아니라 PG 결제 한 건이 됐다. 남은 금액을 컬럼(`remainingAmount`)으로 들고 갈지, 취소 합계로 계산할지, 기존 항목별 행을 어떻게 옮길지 정한다
- [ ] D8 환불 상태: D3로 PROCESSING이 실제로 커밋되는 상태가 된다(PROCESSING → SUCCEEDED | FAILED). 남은 결정은 REQUESTED 제거, 항목 상태 제거, FAILED 재시도 허용
- [ ] D9 받는 쪽이 없는 환불 완료 통지 두 경로를 없앨지, outbox 하나로 살릴지 (추천: 둘 다 없앤다. order는 Feign 응답으로 결과를 이미 안다)
- [ ] D10 보증금 원장 `reference_id`를 보증금 ID로 바꿔 역참조 컬럼을 없앨지, 낙찰 보증금의 끝 상태
- [ ] D11 원인이 결과 ID를 되받아 저장하는 구조(배분의 원장 ID 등) 유지 여부
- [ ] D12 프론트가 `bid-fees` API, 에스크로 이력 API, `PendingSellerIncome.updatedAt`을 쓰는지
- [ ] D13 판매자·주문 에스크로 묶음을 하나로 할지
- [ ] D14 DB에 쓰지 않는 enum 값(`CANCELLED`, `REQUESTED`/`FAILED`, `ORDER`) 데이터가 있는지

### 1-2. 도메인별 작업 (안쪽부터. 도메인 하나에 PR 하나)

- [ ] **지갑 (W1~W4)**: 잠금 통일, `receive`/`return` 메서드 이름, 바깥 의존 인터페이스를 `application/port`로, 중첩 타입 최상위로
- [ ] **에스크로 (E1~E9)**: 아래 '에스크로 설계' 그대로. 추가로 판매자 에스크로 묶음(풀기)·주문 에스크로 묶음(환불 배분), 풀기 잠금, `order_item_id` 유니크, 리스너 DLQ. 팩토리·`ORDER` 삭제 시 `EscrowTest`, `OrderPaymentServiceTest`, `PaymentSearchServiceTest`도 고친다
- [ ] **충전 (C1~C8)**: PG 승인 값 객체 + `Charge.approve(approval)`로 응답 대조 이동, `isRedirectFailed` 사용, pgOrderId 규칙을 `Charge.create`로, `cancel()`·`CANCELLED`·`isSuccess()` 삭제, `Money`
- [ ] **카드 (K1~K7)**: 결과 이벤트 outbox, 중복 결제 확인, 카드 결제를 PG 결제 한 건 단위로 바꾸고 남은 취소 가능 금액을 맡게 함(D7), 승인 응답 대조를 도메인으로, 취소 행을 SUCCESS로 바로 생성, 안 쓰는 필드·enum 정리
- [ ] **주문 결제 (O1~O8)**: 결제 항목 묶음(`PaymentLines` 가칭)으로 검증 3곳 통합, 중복 판단을 `OrderPayment` 존재로, 결제·통지 한 트랜잭션, 실패 코드 매핑, `OrderPayment`가 배분 묶음을 가진 애그리거트가 되어 배분 합계 검사·수단별 남은 환불 가능 금액·환불 배분 계획·구매자 확인을 맡음, 안 쓰는 상태 삭제, `Money`
- [ ] **환불 (R1~R8)**: 환불 수단과 금액 배분을 `OrderPayment`의 환불 계획에서(지갑 먼저, 항목 기준 MIXED 판단과 카드 거래 개수 추측 제거), `PaymentRefund.create`가 총액·사유 검사, 상태 정리(D8), 판매자 반품은 잠금 뒤 계산·배송비 정책 객체, 수단별 실행 분리, 통지 정리(D9), `now()` 한 번, 안 쓰는 저장소 메서드 삭제
- [ ] **경매 보증금 (A1~A8)**: 같은 규칙 세 벌을 `AuctionDepositLedger` 하나로, 반환을 한 행동으로, 원장 참조(D10), `Money`, 낙찰 보증금 끝 상태, consumer의 트랜잭션·재시도를 Service로, 호출자 없는 `bid-fees` API, "수수료"·"보증금" 이름 통일
- [ ] **정산 지급 (S1~S3)**: consumer 로직을 Service로, 원장 부분 유니크, 정산 유형 매핑을 enum으로
- [ ] **발행·정리 (X1~X6)**: outbox 경로를 `PaymentEventPort`로 통일, `OutboxEvent` ID·시각 주입, FAILED 재처리, 이벤트 검증 예외, 컨트롤러 역할 판단을 `RoleGuard`로, 안 쓰는 저장소 메서드·토픽 상수

### 에스크로 설계 (2026-12-11 결정)

**정의**: 주문 항목 하나에 대해, 구매자가 낸 돈 중 판매자 몫을 구매확정까지 묶어 두고, 판매자에게 넘길지(풀림) 구매자에게 돌려줄지(환불)를 정하는 객체. 실제 돈을 담지 않는 약속의 장부이고, 판매자 지갑 입금은 settlement가 맡는다.

**필요한 이유**: 구매확정 전 판매자에게 돈이 가지 않게 하는 구매자 보호, 환불 재원의 한도, 여러 판매자 주문을 항목별 판매자 몫으로 나누기, 정산의 출발점.

**상태와 전이**

```
HELD ──(부분 환불 0회 이상)──→ RELEASED (구매확정. 7일 자동 확정은 지금 이벤트가 오지 않음, T4)
                          └─→ REFUNDED (남은 금액 0)
```

- 환불은 `HELD`에서만 된다. 풀린 뒤에는 판매자 몫이다. order도 구매확정(`COMPLETED`) 뒤에는 취소·반품을 막는다
- 지금 `Escrow.applyRefundAmount`는 `RELEASED`에서도 환불을 허용하고 `PaymentRefundService`는 `isHeld`만 고른다. 엔티티 규칙을 `HELD` 전용으로 맞춘다
- 풀림 → 판매자 입금은 지금처럼 settlement를 거친다(정산 후보 이벤트 → 정산 → 지급 요청 → `Wallet.receiveSettlement`)

**필드**

| 남김 | 이유 |
|---|---|
| `id` | 식별자 |
| `order_id` | 구매확정·환불이 주문 단위로 오고, 같은 주문의 결제 중복 방지·주문 단위 잠금에 쓴다 |
| `order_item_id` | 보관 단위. 지금의 `reference_id` + `reference_type`을 대신한다 |
| `seller_member_id` | 구매확정은 주문+판매자 단위로 온다. 정산 후보 이벤트 수신자, 판매자 반품 환불 확인, 정산 대기 목록·탈퇴 검사 |
| `original_amount` | 처음 보관한 금액 |
| `amount` | 남은 금액. 풀릴 때 판매자 몫. `0 ≤ amount ≤ original_amount` |
| `status`, `created_at`, `released_at` | 상태와 시각. `released_at`은 정산 후보 이벤트에 담긴다 |

| 뺌 | 이유 |
|---|---|
| `reference_type` (`ORDER`) | V22 이전 데이터용. 새로 만드는 것은 모두 `ORDER_ITEM`이고, `ORDER`는 이미 환불 대상에서 빠진다 |
| `buyer_member_id` | 에스크로 역할이 아니다. 돌려줄 대상·수단은 결제(`OrderPayment`, `OrderPaymentAllocation`)가 알고, 주문 주인 확인은 order가 한다. 판매자 반품 환불에서 구매자를 얻는 곳(`PaymentRefundService:199-202`)은 `OrderPayment` 조회로, 구매자 확인(`:541`)은 `OrderPayment` 비교나 삭제로 바꾼다 |
| `refunded_amount` | 읽는 곳이 없다. 원금 − 남은 금액으로 계산된다 |
| `refunded_at`, `updated_at` | 환불 시각은 `PaymentRefund`에 있다. `updated_at`은 조회 응답에만 쓰인다 |

**행동**: `Escrow.hold(...)`(생성, 팩토리 6개를 하나로), `release(now)`, `refund(Money)`(`HELD`에서만, 남은 금액 이하, 0이 되면 `REFUNDED`). 판매자 한 명의 에스크로 묶음을 푸는 판단(`EscrowReleaseService`의 상태 분기·합계·결과 상태)은 일급 컬렉션 후보.

**풀기 단위(D1)**: 구매확정 이벤트가 확정된 주문 항목 ID 목록을 담으므로, 판매자 단위로 HELD를 전부 푸는 지금 방식(`findAllByOrderIdAndSellerMemberId`)을 받은 항목만 푸는 방식으로 바꾼다. 위 판매자 에스크로 묶음은 '받은 항목들의 에스크로 묶음'이 된다.

**미결정**

- [x] `EscrowTransaction` 제거로 결정(2026-12-13): 금액이 바뀌는 출처가 환불 하나뿐이고 그 이력은 `PaymentRefundItem`에 있어 중복 기록이다. 금액이 바뀌는 출처가 둘 이상이 되거나 감사 이력 요구가 생기면 `Escrow` 행동이 기록을 돌려주는 형태로 다시 도입한다(지금 카드 결제는 HOLD 기록이 빠져 있어 두 곳이 어긋난 사례)
  - [ ] 판매자 이력 API(`GET /seller/orders/{orderId}/escrow-transactions`) 사용 여부 확인. 쓰면 `Escrow`와 `PaymentRefundItem`을 합쳐 조회로 대체하고, 안 쓰면 API와 테이블을 함께 제거
  - [ ] 제거 전 `PaymentRefundItem`의 금액·시각으로 이력을 다시 만들 수 있는지 확인
  - [ ] 테이블 삭제는 마이그레이션으로, db-migration과 payment를 함께 배포
- [ ] 반품 왕복 배송비 6,000원: 반품 항목마다 공제되고(order가 항목별로 요청), 남는 금액이 `HELD`로 남아 정산되지 않고 판매자 탈퇴 검사를 막는다. 반품된 항목은 구매확정으로 풀리지 않는다(오히려 수동 확정이 반품 중 항목을 푸는 문제가 있다, T4). 공제 기준(요청·항목·주문당)과 남는 금액을 판매자 몫으로 반품 완료 시 풀지(`settleReturn` 등) 정한다 (T10)

**마이그레이션**: `ORDER` 참조 데이터가 남아 있으면 중단하는 검사를 먼저 두고, 컬럼 삭제는 db-migration과 payment를 함께 배포한다. settlement 이벤트 계약(`amount`, `releasedAt`)은 바뀌지 않는다.

### PG 호출과 트랜잭션 설계 (2026-12-13 결정, D3)

PG(Toss) 승인·취소는 DB 트랜잭션 안에서 부르지 않는다. 트랜잭션이 없는 Service가 세 단계를 차례로 부른다.

```
① 트랜잭션 1: 의도 커밋   충전·카드 결제·환불을 PENDING/PROCESSING으로 저장, 검증, 에스크로 예약(환불)
② 트랜잭션 없이 PG 호출   DB 락을 잡지 않은 상태
③ 트랜잭션 2: 결과 커밋   성공 → 승인 + 지갑 입금 등 / 실패 → FAILED 기록 + 예약 되돌리기
```

- 최종 결과(지갑 입금 등)를 PG 전에 커밋하지 않는다. PG가 실패하면 없는 돈이 생긴다.
- `@TransactionalEventListener(AFTER_COMMIT)`은 알림·이벤트 발행에 쓴다(outbox 발행이 이미 이 방식, 카드 결과 이벤트도 outbox로 옮긴다, P8). PG 승인은 그 결과로 응답하고 ③을 해야 하므로 이벤트 리스너에 넣지 않고 Service가 순서대로 부른다.
- 해결되는 것: 실패 기록 롤백(P7, ③이 별도 트랜잭션), 트랜잭션 안 외부 호출, 커밋되지 않던 PENDING·PROCESSING 상태(D8).
- PG는 승인했는데 ③이 실패하면 PG 취소로 보상한다.
- 서버가 ②와 ③ 사이에 죽어 PENDING/PROCESSING이 오래 남으면, 복구 잡이 Toss 결제 조회로 실제 결과를 확인해 ③을 마무리한다. 이 복구 잡은 새로 만든다.
- 환불(카드 취소)도 같다: ① 에스크로 차감 + 환불 PROCESSING 커밋 → ② Toss 취소 → ③ SUCCEEDED + 지갑 입금(지갑 배분분) 커밋, 실패 시 FAILED + 에스크로 차감 되돌리기. 이렇게 하면 환불 부분 커밋(P2)도 구조적으로 사라진다.

### 결제 수단과 환불 설계 (2026-12-13 결정)

- **혼합 결제 유지**: 주문 하나를 금액으로 나눠 낸다(예: 5만 원 = 지갑 3만 + 카드 2만). 항목마다 수단을 정하는 방식이 아니다. 결제 API는 나중에 만들고, 이번 리팩터링은 구조만 혼합 결제가 들어갈 수 있게 바꾼다.
- **돈이 어디서 왔나(결제 수단)와 누구 몫인가(에스크로)를 나눈다**: 에스크로는 지금처럼 주문 항목별 판매자 몫이고 결제 수단을 모른다. 수단은 `OrderPayment`의 배분이 안다.
- **`OrderPayment`가 배분 묶음을 가진 애그리거트**: 생성 시 배분 합계 = 총액, 수단별 남은 환불 가능 금액을 안다. 그래서 `OrderPaymentAllocation`, `PaymentRefundAllocation`, `PaymentAllocationMethod`, `MIXED` 값은 삭제하지 않고 역할을 준다. `OrderPaymentMethod`/`PaymentRefundMethod`의 `MIXED`를 저장할지 배분에서 계산할지는 구현 때 정한다.
- **환불 배분 규칙: 지갑 먼저.** 환불 금액을 지갑 배분의 남은 금액까지 지갑으로 돌려주고, 나머지를 카드로 취소한다. 환불은 `OrderPayment`에 배분 계획을 받아 지갑 입금·카드 취소를 실행하고 결과를 `PaymentRefundAllocation`에 남긴다. 지금의 항목 기준 MIXED 판단(`PaymentRefundService:351-372, 576-624`)은 이 방식과 맞지 않아 없앤다.
- **카드 결제 단위**: 카드 부분은 주문의 일부 금액에 대한 PG 결제 한 건이다. 지금처럼 주문 항목마다 카드 거래 행을 쪼개는 구조는 맞지 않는다. 취소도 항목이 아니라 금액 단위다(D7).

## 2단계: settlement

- [ ] `SettlementPayoutService`: 정산 상태 판단(8곳)을 정산 엔티티로
- [ ] `MonthlySettlementService`: 수수료율·정산 기간 계산을 정책 객체로

## 3단계: order

- [ ] `OrderCancelService`, `ReturnInspectService`, `OrderConfirmService`: 상태 판단·소유자 확인을 엔티티로 (payment 환불 정리 이후)
- [ ] payment T4의 order 쪽 원인: `OrderAutoConfirmScheduler`가 구매확정 이벤트를 보내지 않음, `OrderConfirmService`가 반품 중 항목이 있어도 판매자별 이벤트를 보냄. D1대로 자동 확정도 `AUTO` 이벤트를 보내고, 이벤트에 확정된 주문 항목 ID 목록을 담는다 (돈 문제라 3단계를 기다리지 않는다)
- [ ] payment T2에 맞춰 order `PaymentClient`의 Feign 경로를 `/internal/payments`로 변경

## 4단계: auction, product

- [ ] auction: consumer 4개의 로직을 Service로, `AuctionSchedulerService` 마감 판단(`isClosableAt`)·낙찰가 수수료 계산을 도메인으로
- [ ] product: consumer 3개의 로직을 Service로, 상태 판단 정리

## 5단계: member

- [ ] 이메일·계좌 인증의 시도 횟수·만료 판단, 회원 상태 판단을 엔티티로 (`Member.isActive()` 재사용). 돈과 무관하고 독립적이라 다른 단계 사이에 끼워 넣어도 된다

## 6단계: notification, ai, cart

- [ ] `NotificationService`(618줄): 알림 문구 조립 분리 중심
- [ ] ai, cart: 남은 위반 정리

## 마지막: 서비스 사이 금액 타입

- [ ] 각 모듈에 금액 값 객체가 들어간 뒤 Kafka·Feign 계약의 금액을 정수로 맞춘다. 받는 쪽이 두 형식을 모두 받게 먼저 배포하고, 그다음 보내는 쪽을 바꾼다

## 진행 중 알게 된 것 (계속 추가)

- 예외 타입을 바꾸면 그 예외를 `catch`해 결과 코드를 정하는 곳을 함께 고친다 (`OrderPaymentApiService` 사례).
- 상태를 없애거나 컬럼을 지우는 마이그레이션은 "남은 데이터가 있으면 중단"하는 검사를 먼저 두고, db-migration과 서비스를 함께 배포한다.
- 서비스 사이 계약(API 경로, 이벤트 형식)을 바꿀 때는 서비스가 따로 배포되므로 받는 쪽이 옛 형식과 새 형식을 모두 받게 먼저 배포하고, 보내는 쪽을 바꾼 뒤, 옛 형식을 지운다.
- 사실을 가진 서비스가 그 사실을 이벤트로 알린다. 다른 서비스의 규칙(예: order의 7일 자동 확정)을 받는 쪽에서 다시 계산하지 않는다.
