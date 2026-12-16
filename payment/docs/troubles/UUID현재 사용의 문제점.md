# 현재 UUID 사용시 나타나는 문제점 (2026-12-16)

## 1. 현재 방식

payment 모듈은 서비스가 IdentifierGenerator를 통해 UUID를 생성해서 객체에 넣는다.

```java
// domain/service/IdentifierGenerator.java (포트)
UUID generateUuid();

// infrastructure/provider/UuidIdentifierGenerator.java (구현)
return UUID.randomUUID();   // UUID v4, 완전 랜덤
```

```java
// 예: WalletCreateService
Wallet wallet = Wallet.create(identifierGenerator.generateUuid(), command.memberId(), command.createdAt());
walletRepository.save(wallet);
```

- 엔티티 14개(`Wallet`, `Charge`, `Escrow`, `OrderPayment`, `WalletTransaction` 등)에는 모두 `@Id`만 붙어 있다.
- `@GeneratedValue`, `@Version`, `Persistable`을 쓴 엔티티는 하나도 없다.

## 2. 문제: 새 엔티티를 저장할 때 SELECT가 한 번 더 나간다 (확인됨)

### 로컬 확인 결과

`POST /api/payments/charge`를 한 번 보내고 `show-sql`을 켜서 SQL을 확인해 보았다. 새로 저장하는 `Charge`인데 `insert` 앞에 `select`가 먼저 나가고 있었다.

![charge 저장 시 select가 insert 앞에 나간다](images/payment-charge-select-before-insert.png)

1. 충전할 지갑 조회 쿼리
2. 예상을 하지 못한 쿼리
3. 충전 금액을 저장하는 쿼리

이번에만 발생한 쿼리일 수도 있어, 여러 번 요청을 보내 보았다.

#### 연속 3건 요청

같은 요청(`POST /api/payments/charge`)을 금액만 바꿔 3번 보냈다. 요청마다 같은 SQL 3줄이 반복되었다.

![charge 3건 연속 요청 시 SQL](images/charge-3-requests-select-before-insert.png)

### 원인

**ID는 애플리케이션이 직접 만들어 넣는데, Spring Data는 ID가 null인지로 새 Entity인지 판단하기 때문이다.**

따져 보니 두 가지가 서로 맞지 않았다.

- **ID를 누가 만드는가**: 서비스가 `IdentifierGenerator`로 UUID를 만들어 객체를 생성할 때 ID를 미리 채운다. (예: `Wallet.create(identifierGenerator.generateUuid(), ...)`) DB나 JPA가 ID를 만들어 주는 방식(`@GeneratedValue`)이 아니다.
- **새 Entity인지 누가 판단하는가**: Spring Data의 `save()`가 `isNew()`로 판단한다. 엔티티에 `@Version`이나 `Persistable`이 없으면 **ID가 null인지**만 본다.

한 요청에서 나간 3줄을 하나씩 따져 보았다.

| 순서 | SQL | 의미 | 필요한가 |
|---|---|---|---|
| 1 | `select ... from payment.wallet where member_id=?` | 충전할 회원의 지갑을 찾는 쿼리다. `CreateChargeService`의 지갑 조회이고, 지갑이 없으면 `WALLET_NOT_FOUND`가 되니 필요한 조회다. | 필요하다 |
| 2 | `select ... from payment.charge where charge_id=?` | 방금 만든 `Charge`를 `save()`할 때 나가는 조회다. 같은 id가 이미 있는지 확인하는 쿼리인데, 방금 `UUID.randomUUID()`로 만든 id라 결과는 항상 비어 있다. | **불필요하다 (문제)** |
| 3 | `insert into payment.charge (...) values (...)` | `Charge`를 실제로 저장하는 쿼리다. 이 줄만 있으면 충분하다. | 필요하다 |

- 3번 요청하니 불필요한 SELECT도 3번 나갔다. 요청 수만큼 그대로 늘어난다.
- 1번과 2번은 둘 다 SELECT라 비슷해 보이지만, 1번은 `member_id`(업무 키)로 조회하고 2번은 방금 만든 `charge_id`로 조회한다는 점이 다르다.
- 고치고 나면 1번과 3번만 남아야 한다.


흐름은 다음과 같았다.
1. 서비스가 ID를 미리 채운 새 객체를 `save()`에 넘긴다.
2. `save()`는 `isNew()`로 분기한다. (개념 코드)
   ```java
   if (entityInformation.isNew(entity)) {
       em.persist(entity);      // 새 Entity: 바로 INSERT
   } else {
       return em.merge(entity); // 기존 Entity: 먼저 조회한 뒤 반영
   }
   ```
3. ID가 이미 채워져 있어서 `isNew()`가 `false`가 된다. 새 Entity인데도 `merge`로 가 버린다.
4. `merge`는 DB에 같은 ID의 행이 이미 있을 수 있다고 보고 먼저 `select ... where charge_id=?`를 보낸다. 행이 없으면 그다음에 INSERT한다.
5. 방금 `UUID.randomUUID()`로 만든 ID라 이 SELECT는 항상 비어 있다. 위 표의 **2번 쿼리**가 이것이다.

### ID를 저장 전에 만들어야 하는 이유

ID를 JPA(`@GeneratedValue`)에 맡기면 이 문제가 사라질 것 같았다. 그래서 `IdentifierGenerator`를 쓰는 곳을 전부 확인해 보았고, 저장하기 전에 ID가 필요한 곳이 있었다.

#### 예시 1. 충전 요청: ID로 다른 값을 만든다

`CreateChargeService`는 `chargeId`를 먼저 만들고, 이 ID로 토스에 넘길 주문번호(`pgOrderId`)를 만든다.

```java
UUID chargeId = identifierGenerator.generateUuid();
String pgOrderId = generatePgOrderId(chargeId);   // "CHARGE-" + chargeId
```
`Charge`는 `pgOrderId`가 null일 수 없다(`Objects.requireNonNull`). 그래서 `Charge`를 만드는 순간 ID가 이미 있어야 한다. `@GeneratedValue`는 `save()`를 해야 ID가 생기니 순서가 맞지 않는다.

#### 예시 2. 출금 요청: 저장 전에 서로를 참조한다
`WithdrawService`는 출금 요청(`WithdrawRequest`)과 지갑 거래(`WalletTransaction`)를 둘 다 만든 뒤에 저장한다.

```java
WithdrawRequest withdrawRequest = WithdrawRequest.create(identifierGenerator.generateUuid(), ...);
WalletTransaction walletTransaction = withdrawRequest.withdrawFrom(wallet, identifierGenerator.generateUuid(), now);
saveWithdrawal(wallet, walletTransaction, withdrawRequest);   // 여기서 처음 저장
```
지갑 거래는 어떤 출금 요청에서 나온 거래인지 알기 위해 출금 요청의 ID를 가리킨다. 그런데 이 시점에는 둘 다 아직 저장 전이다. ID를 저장할 때 만들면 `withdrawFrom`을 부르는 순간 출금 요청의 ID가 없다.

## 해결 방법

원인이 "ID를 직접 넣는데 `isNew()`는 그걸 모른다"였으니, 방향은 두 가지다. `isNew()`가 알게 만들거나, ID를 만드는 방식을 바꾸는 것이다. 이 중 3가지 방법을 정리했다.

### 방법 1. `Persistable<UUID>`를 구현해서 `isNew()`를 직접 알려 준다

엔티티가 `Persistable`을 구현하고 `isNew()`에서 "새로 만든 객체인지"를 직접 돌려준다. 새로 만든 객체면 `true`라서 `save()`가 `merge`가 아니라 `persist`를 탄다.

```java
@MappedSuperclass
public abstract class AssignedIdEntity implements Persistable<UUID> {

    @Transient
    private boolean isNew = true;       // 만들 때는 새 객체

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostPersist
    @PostLoad
    void markNotNew() {                 // 저장되었거나 DB에서 읽어 온 객체는 새 객체가 아니다
        this.isNew = false;
    }
}
```
- ID를 서비스가 만드는 지금 구조를 그대로 둔다. 저장 전에 ID가 필요한 곳(예시 1, 2)을 고치지 않아도 된다.
- 스키마 변경이 없다.
- 공통 부모(`@MappedSuperclass`) 하나에 두면 엔티티 14개가 상속만 하면 된다.
- `Persistable`은 `getId()`를 요구한다. 엔티티마다 ID getter 이름이 달라서(`getId()`, `getChargeId()`, `getRefundId()` 등) 엔티티별로 `getId()`를 맞춰야 한다. 이 프로젝트에서는 ID 필드를 모두 `id`로 통일해서 이 부분을 해결했다.

### 방법 2. `@Version`을 추가한다

엔티티에 버전 컬럼을 추가한다. `@Version`이 있으면 Spring Data는 "버전이 null이면 새 객체"로 판단하니, ID가 채워져 있어도 `persist`를 탄다.

```java
@Version
private Long version;
```

- 엔티티를 거의 고치지 않아도 되고, 낙관적 락도 같이 얻는다.
- 테이블 14개에 `version` 컬럼을 추가하는 Flyway 마이그레이션이 필요하다.
- 낙관적 락이 새로 걸리기 때문에, 지금 비관적 락(`for update`)으로 동시성을 다루는 곳과 어떻게 맞물리는지 따로 확인해야 한다. 동시 수정 시 `OptimisticLockException`이 새로 생길 수 있다.

### 방법 3. `@GeneratedValue`로 ID 생성을 JPA에 맡긴다

서비스가 ID를 만들지 않고, 저장(`persist`)할 때 Hibernate가 UUID를 만든다. ID가 없는 새 객체는 `isNew()`가 `true`라서 SELECT가 나가지 않는다.

```java
@Id
@GeneratedValue
private UUID id;
```

- JPA에서 가장 흔한 방식이고 엔티티에 별도 장치를 둘 필요가 없다.
- 객체를 만드는 시점에는 ID가 없다. 그래서 위의 예시 1(`Charge`의 `pgOrderId`)과 예시 2(출금 요청과 거래의 참조)처럼 저장 전에 ID가 필요한 곳은 구조를 바꿔야 한다.
- 묶음 ID(`groupId`)와 Kafka 메시지 `eventId`는 엔티티 PK가 아니라서 `IdentifierGenerator`가 그대로 필요하다.
- `IdentifierGenerator`를 쓰는 곳 39군데 중 PK로 쓰는 곳을 전부 고쳐야 한다.

### 비교

| | 방법 1. `Persistable` | 방법 2. `@Version` | 방법 3. `@GeneratedValue` |
|---|---|---|---|
| 불필요한 SELECT 제거 | 된다 | 된다 | 된다 |
| 스키마 변경 | 없다 | 필요하다 (`version` 컬럼) | 없다 |
| 기존 서비스 코드 변경 | 거의 없다 | 거의 없다 | 많다 |
| 저장 전에 ID가 필요한 곳 | 그대로 쓴다 | 그대로 쓴다 | 구조를 바꿔야 한다 |
| 주의할 점 | 엔티티별 `getId()` 맞추기 | 동시성(락) 동작 변화 | 영향 범위가 가장 크다 |

## 선택한 방법: 방법 1 (`Persistable<UUID>`)

방법 1로 진행하기로 했다.

- 저장 전에 ID가 필요한 곳(예시 1, 2)이 있어서, ID를 서비스가 만드는 지금 구조를 바꾸고 싶지 않았다. 방법 3은 이 구조를 바꿔야 한다.
- 방법 2는 테이블마다 `version` 컬럼을 추가해야 하고, 낙관적 락이 새로 생겨 동시성 동작이 달라질 수 있다.
- 방법 1은 스키마 변경이 없고, 서비스 코드도 거의 그대로 둔 채 `isNew()`만 바로잡는다.

### 왜 SELECT가 사라지는가

문제의 시작은 `save()`가 ID가 있다는 이유만으로 새 객체를 기존 객체로 판단한 것이었다. `isNew()`를 직접 알려 주면 이 판단이 바뀐다.

| 객체 | 플래그 | `save()`의 동작 |
|---|---|---|
| 새로 만든 객체 | `true` | `persist`로 가서 확인 SELECT 없이 바로 INSERT한다. |
| DB에서 읽어 온 객체, 저장이 끝난 객체 | `false` | 지금처럼 `merge`로 간다. 같은 트랜잭션에서 읽어 온 객체라면 추가 SELECT 없이 변경 감지로 UPDATE한다. |

- `persist`는 "새 객체"라는 전제라서 DB에 같은 ID가 있는지 먼저 조회하지 않는다. 확인 SELECT가 나가던 곳은 `merge`였다.
- 플래그를 `@PostLoad`, `@PostPersist`에서 `false`로 돌리는 이유는, 읽어 온 객체를 수정해서 다시 `save()`할 때 `persist`로 가지 않게 하려는 것이다.
- 같은 ID가 이미 있는 경우는 SELECT로 알아내는 게 아니라, INSERT 때 PK 제약 위반으로 막힌다. 중복 방지는 원래 DB 제약의 몫이었다.

### 적용 내용

1. 엔티티마다 달랐던 ID 필드 이름을 `id`로 통일했다. (`chargeId`, `escrowId`, `refundId` 등 9개 → `id`) 이렇게 하면 Lombok `@Getter`가 `getId()`를 만들어 줘서 `Persistable`이 요구하는 `getId()`를 따로 구현하지 않아도 된다. DB 컬럼명(`charge_id` 등)은 `@Column` 그대로라 스키마는 바뀌지 않는다.
2. `Persistable<UUID>`를 구현한 `AssignedIdEntity`(`@MappedSuperclass`)를 만들고, 엔티티 14개가 상속하게 했다.

### 적용 결과

적용 전과 같은 요청을 다시 보내고 `show-sql`로 확인했다.

| 요청 | 적용 전 | 적용 후 |
|---|---|---|
| `POST /charge` | `select wallet` → `select charge` → `insert charge` | `select wallet` → `insert charge` |
| `POST /withdrawals` | `select wallet` → `select wallet_transaction` → `select withdraw_request` → `insert wallet_transaction` → `insert withdraw_request` → `update wallet` (6개) | `select wallet` → `insert wallet_transaction` → `insert withdraw_request` → `update wallet` (4개) |
| 출금 완료 처리(`complete`) | 확인하지 않음 | `select withdraw_request ... for no key update` → `update withdraw_request` |

- 새로 만든 엔티티를 저장할 때 나가던 확인용 SELECT가 사라지고 `insert`만 남았다.
- 지갑 조회(`payment.wallet`)처럼 업무상 필요한 SELECT는 그대로 남았다.
- 읽어 온 엔티티를 수정해서 저장하는 흐름(출금 후 지갑 `update`, 출금 완료 처리)도 기존처럼 `select` 후 `update`만 나갔다.
- 바꾼 JPQL(`withdrawRequest.id`)이 실제 요청(출금 완료 처리)에서 정상 동작했다.
- payment 모듈 테스트 281개가 모두 통과했다.

직접 SQL로 확인한 엔티티는 `Charge`, `WalletTransaction`, `WithdrawRequest`다. 나머지 엔티티는 같은 부모를 상속해서 같은 효과일 것으로 보지만 SQL로 확인하지는 못했다.
