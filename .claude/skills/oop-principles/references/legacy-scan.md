# 기존 코드 수정 전 스캔

기존 Service·엔티티에 기능을 추가하거나 수정할 때, 코드를 쓰기 **전에** 따르는 절차다. 목적은 두 가지다: 새 코드가 주변의 나쁜 패턴을 답습하지 않게 하는 것, 그리고 사용자가 동의하지 않은 범위를 고치지 않는 것.

## Step 1: 대상과 연관 클래스를 함께 읽는다

| 수정 대상 | 함께 읽을 클래스 |
|---|---|
| `XxxService` | `Xxx` 엔티티, 관련 enum(`domain/enumtype`), Service가 쓰는 다른 도메인 객체 |
| `XxxController` | 호출하는 Service(또는 UseCase 구현체), Request/Response DTO |
| `Xxx` 엔티티 | 이 엔티티를 쓰는 Service들 (`grep -rl "Xxx" application/`) |

## Step 2: 이 패턴을 찾는다 (수정하는 메서드와 그 메서드가 부르는 코드 범위)

**Tell Don't Ask 위반** — Service에서:
```java
if (member.getStatus() == MemberStatus.PENDING_VERIFICATION) { ... }
if (x.getField() != null && !x.getField().isBlank()) { ... }
if (auction.getEndedAt().isAfter(LocalDateTime.now())) { ... }
```

**Service에 있는 도메인 로직** — 엔티티/enum으로 옮길 대상:
- 금액·수수료·할인·정산액 계산
- 상태 전이 가능 여부 판단
- 소유자·권한 확인 (`x.getSellerId().equals(sellerId)`)
- 기간·만료 판단

**계층 방향 위반** — 수정하는 Service가:
- `presentation.dto`의 Request/Response를 import한다
- `infrastructure`의 Kafka publisher·Redis·HTTP 클라이언트를 Port 없이 직접 쓴다

**엔티티에 이미 있는데 안 쓰는 메서드** — `getStatus() == X`를 쓰는데 엔티티에 `isX()`가 이미 있는 경우. 가장 먼저 확인한다.

## Step 3: 결과에 따라 진행한다

**위반이 없으면** 보고 없이 바로 작성한다.

**위반이 있으면** 코드를 쓰기 전에 이 형식으로 보고하고 기다린다:

```
📋 사전 스캔 결과
- [AuctionSchedulerService.java:63] 상태를 getter로 꺼내 판단 → Auction.isClosableAt(now)로 이동
- [AuctionSchedulerService.java:73] 수수료 차감 계산이 Service에 있음 → Bid로 이동

요청하신 작업과 함께 위 항목도 고칠까요? 아니면 요청 부분만 수정할게요.
```

- 사용자가 "같이 고쳐"라고 하면 고치고, 아니면 요청 범위만 수정한다.
- **어느 경우든 새로 작성하는 코드는 원칙대로 쓴다.** 기존 Service가 getter로 판단하더라도 새로 추가하는 메서드에 같은 패턴을 쓰지 않는다. 새 판단이 필요하면 엔티티에 메서드를 추가한다 — 이건 요청 범위 안의 작업이다.
- 수정하는 메서드와 무관한 곳에서 본 위반은 목록 끝에 "범위 밖" 으로 따로 적되 고치자고 권하지 않는다.

## 기존 구조에 새 변형을 추가하라는 요청일 때

- **if/else·switch 타입 분기에 새 타입 추가**: 이미 변형이 둘 이상이고 하나가 더 확정된 상황이다. 값만 다르면 enum 필드로, 협력 객체가 다르면 전략으로 바꾸는 안을 **보고에 포함해 먼저 묻는다.** 동의하면 전환 후 추가하고, 아니면 기존 방식으로 추가한다.
- **`abstract class` 상속 구조에 새 하위 클래스 추가**: 합성으로 바꾸는 안을 보고에 포함해 먼저 묻는다.
- **기존 `UseCase` 인터페이스가 있는 Service에 메서드 추가**: 기존 구조를 따라 인터페이스에도 추가한다. 인터페이스를 없애는 건 별도 요청이 있을 때만.
