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

- [ ] **에스크로**: 보관 → 풀림/환불 상태 전이, 금액을 `Money`로. 결제·환불·정산이 모두 거친다
- [ ] **충전, 카드 거래**: `ConfirmChargeService`, `CardPaymentConfirmService`. Toss 응답 처리 규칙, `CardTransaction` 잔여 금액 계산
- [ ] **주문 결제**: `OrderPaymentService`, `OrderPaymentApiService`. 품목 합계 계산, 실패 코드 매핑(모든 `IllegalArgumentException`을 잔액 부족으로 보는 문제)
- [ ] **환불**: `PaymentRefundService`(930줄). 앞 단계 이후 대부분 위임만 남는다. 결제 수단별 실행은 전략 객체 후보
- [ ] **경매 보증금**: `AuctionDepositService`, 배치 장부. `longValueExact()` 변환 정리
- [ ] **정산 지급**: `SellerSettlementPayoutRequestedEventConsumer`가 `Wallet`을 직접 다루는 것을 Service로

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
