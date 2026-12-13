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

- [ ] **에스크로**: 보관 → 풀림/환불 상태 전이, 금액을 `Money`로. 결제·환불·정산이 모두 거친다. 설계 결정은 아래 '에스크로 설계'
- [ ] **충전, 카드 거래**: `ConfirmChargeService`, `CardPaymentConfirmService`. Toss 응답 처리 규칙, `CardTransaction` 잔여 금액 계산
  - 카드 결제의 "남은 취소 가능 금액"을 아는 객체가 없다. `PaymentRefundService`가 취소 내역을 모아 `Map`으로 계산하고, `CardTransaction.remainingAmount`는 저장만 하고 읽지 않는다. 취소는 원 결제의 행동(`originalPayment.cancel(...)`) 후보
  - `ConfirmChargeFailureService:67`이 `getChargeStatus() == REDIRECT_FAILED`로 비교한다. `Charge.isRedirectFailed()`가 이미 있다
  - `ConfirmChargeService:58-65`의 PG 주문 ID·요청 금액 비교를 `Charge`로
- [ ] **주문 결제**: `OrderPaymentService`, `OrderPaymentApiService`. 품목 합계 계산, 실패 코드 매핑(모든 `IllegalArgumentException`을 잔액 부족으로 보는 문제)
- [ ] **환불**: `PaymentRefundService`(930줄). 앞 단계 이후 대부분 위임만 남는다. 결제 수단별 실행은 전략 객체 후보
- [ ] **경매 보증금**: `AuctionDepositService`, 배치 장부. `longValueExact()` 변환 정리
- [ ] **정산 지급**: `SellerSettlementPayoutRequestedEventConsumer`가 `Wallet`을 직접 다루는 것을 Service로

### 에스크로 설계 (2026-12-11 결정)

**정의**: 주문 항목 하나에 대해, 구매자가 낸 돈 중 판매자 몫을 구매확정까지 묶어 두고, 판매자에게 넘길지(풀림) 구매자에게 돌려줄지(환불)를 정하는 객체. 실제 돈을 담지 않는 약속의 장부이고, 판매자 지갑 입금은 settlement가 맡는다.

**필요한 이유**: 구매확정 전 판매자에게 돈이 가지 않게 하는 구매자 보호, 환불 재원의 한도, 여러 판매자 주문을 항목별 판매자 몫으로 나누기, 정산의 출발점.

**상태와 전이**

```
HELD ──(부분 환불 0회 이상)──→ RELEASED (구매확정, 수동/7일 자동)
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

**미결정**

- [x] `EscrowTransaction` 제거로 결정(2026-12-13): 금액이 바뀌는 출처가 환불 하나뿐이고 그 이력은 `PaymentRefundItem`에 있어 중복 기록이다. 금액이 바뀌는 출처가 둘 이상이 되거나 감사 이력 요구가 생기면 `Escrow` 행동이 기록을 돌려주는 형태로 다시 도입한다(지금 카드 결제는 HOLD 기록이 빠져 있어 두 곳이 어긋난 사례)
  - [ ] 판매자 이력 API(`GET /seller/orders/{orderId}/escrow-transactions`) 사용 여부 확인. 쓰면 `Escrow`와 `PaymentRefundItem`을 합쳐 조회로 대체하고, 안 쓰면 API와 테이블을 함께 제거
  - [ ] 제거 전 `PaymentRefundItem`의 금액·시각으로 이력을 다시 만들 수 있는지 확인
  - [ ] 테이블 삭제는 마이그레이션으로, db-migration과 payment를 함께 배포
- [ ] 반품 왕복 배송비 6,000원: 반품 환불 뒤 이 금액이 `HELD`로 남는다. 반품된 항목의 에스크로가 구매확정으로 풀리는지 order 코드로 확인하고, 판매자 몫이면 반품 완료 시 풀지(`settleReturn` 등) 정한다

**마이그레이션**: `ORDER` 참조 데이터가 남아 있으면 중단하는 검사를 먼저 두고, 컬럼 삭제는 db-migration과 payment를 함께 배포한다. settlement 이벤트 계약(`amount`, `releasedAt`)은 바뀌지 않는다.

## 2단계: settlement

- [ ] `SettlementPayoutService`: 정산 상태 판단(8곳)을 정산 엔티티로
- [ ] `MonthlySettlementService`: 수수료율·정산 기간 계산을 정책 객체로

## 3단계: order

- [ ] `OrderCancelService`, `ReturnInspectService`, `OrderConfirmService`: 상태 판단·소유자 확인을 엔티티로 (payment 환불 정리 이후)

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
