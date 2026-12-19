# Settlement Service

`settlement` 모듈은 판매자 정산을 담당합니다. payment가 알려 준 정산 후보를 정산 항목으로 쌓고, 판매자가 요청하면 항목을 묶어 정산을 만들어 payment에 입금을 요청하고, 그 결과를 정산 상태에 반영합니다. 실패한 지급은 스케줄러가 다시 시도합니다.

## 1. 한눈에 보는 역할

- 정산 후보 이벤트(`payment.settlement-candidate-created`)를 받아 수수료(10%, 원 미만 버림)를 정해 `settlement_item`으로 적재한다. `escrowId`로 중복 적재를 막는다.
- 판매자가 정산할 항목을 골라서, 또는 정산 가능한 항목 전체를 요청하면 `Settlement`를 `PROCESSING`으로 만들고 항목을 연결한다. 같은 항목의 동시 요청은 항목 비관적 락으로 막는다.
- 정산을 만든 직후 payment 내부 API를 Feign으로 호출해 판매자 지갑에 입금하고, 결과로 `COMPLETED` 또는 `FAILED`로 바꾼다. 요청 응답에 이 결과가 담긴다.
- 10분마다 재시도 가능한 사유로 `FAILED`인 정산과 5분 넘게 `PROCESSING`인 정산을 다시 지급한다. payment가 `settlementId`로 멱등하게 처리한다.
- 재시도할 수 없는 사유의 `FAILED` 정산은 운영 API로 수동 재지급한다.
- 정산하지 않은 항목은 계속 보관한다. 월 단위 일괄 정산은 없다.

## 2. 전체 흐름도

```mermaid
flowchart TD
    A[payment.settlement-candidate-created] --> B[SettlementItem 적재: UNASSIGNED]
    B --> C[판매자 정산 요청: 항목 선택 또는 전체]
    C --> D[항목 락 후 Settlement 생성: PROCESSING, 항목 ASSIGNED]
    D --> E[payment 내부 API 입금 Feign 호출]
    E -->|성공| F[COMPLETED]
    E -->|실패| G[FAILED + 사유]
    G --> H{재시도 가능 사유?}
    H -->|예| I[10분 스케줄러 재시도]
    H -->|아니오| J[운영자 수동 재지급]
    I --> E
    J --> E
    K[5분 넘게 PROCESSING] --> E
```

상태: `PROCESSING → COMPLETED / FAILED`, `FAILED → PROCESSING`(재시도). `PENDING` 상태와 정산 유형(월/부분)은 없다.

## 3. 실행 정보

| 항목 | 값 |
|---|---|
| 서비스 이름 | `settlement-service` |
| 내부 실행 포트 | `8085` |
| Docker 노출 포트 | `8085:8085` |
| Docker 이미지 실행 프로필 | `prod` |
| DB | PostgreSQL `goods_mall`, 기본 스키마 `settlement` |
| Swagger Docs | `/v3/api-docs` |
| Swagger UI | `/swagger-ui.html` |

추가 메모:

- 현재 저장소 기준 Docker 실행은 `prod` 프로필의 `application.yml` 기본값을 사용합니다.
- `Eureka`, `Config Server` 설명은 `settlement/src/main/resources/application-local.yml` 또는 외부 설정을 따로 붙이는 경우에만 해당합니다.

직접 호출 기준 기본 주소:

```text
http://localhost:8085
```

Gateway 경유 기준 기본 주소:

```text
http://localhost:8080
```

## 4. Docker 기준 실행

### 3.1 컨테이너 빌드/실행 방식

`settlement/Dockerfile`은 멀티 스테이지 빌드입니다.

- 빌드 스테이지: `eclipse-temurin:21-jdk`
- 런타임 스테이지: `eclipse-temurin:21-jre`
- 빌드 산출물: `settlement-0.0.1-SNAPSHOT.jar`
- 컨테이너 시작 명령: `java -Dspring.profiles.active=prod -jar /app/app.jar`
- 컨테이너 노출 포트: `8085`

Docker/AWS 환경에서는 기본적으로 `prod` 프로필로 실행됩니다.

### 3.2 docker-compose 기준 settlement 설정

현재 `docker-compose.dev.yml` 기준 `settlement` 컨테이너는 아래 값으로 실행됩니다.

- 컨테이너 이름: `goods-mall-settlement`
- 포트 매핑: `8085:8085`
- `env_file`: `.env`
- `DB_URL`: `${DB_URL}`
- `DB_USER_NAME`: `${DB_USER_NAME}`
- `DB_USER_PASSWORD`: `${DB_USER_PASSWORD}`
- `KAFKA_BOOTSTRAP_SERVERS`: `${SPRING_KAFKA_BOOTSTRAP_SERVERS}`

컨테이너 내부 통신 기준 의존 서비스:

- Kafka: `${SPRING_KAFKA_BOOTSTRAP_SERVERS}` 값이 `kafka:9092`를 가리키도록 주입
- PostgreSQL: `${DB_URL}`

현재 로컬 Docker 실행 경로에서는 `settlement` 컨테이너가 Eureka 또는 Config Server를 직접 사용하지 않습니다.

### 3.3 Docker에서 필요한 환경변수

| 분류 | 환경변수 |
|---|---|
| DB | `DB_URL`, `DB_USER_NAME`, `DB_USER_PASSWORD` |
| Kafka | `SPRING_KAFKA_BOOTSTRAP_SERVERS` 값을 컨테이너 환경변수 `KAFKA_BOOTSTRAP_SERVERS`로 전달 |
| payment 호출 | `SERVICES_PAYMENT_URL` (예: `http://payment:8082`). `.env`로 주입 |
| Batch | 현재 Docker 실행 기준 별도 주입 없음. 기본값은 `application.yml`의 cron/zone 설정 사용 |

Settlement Kafka 토픽, 컨슈머 그룹, retry 값은 현재 코드 상수로 고정합니다.

## 5. AWS 배포 고려사항

### 4.1 AWS에서 반드시 분리해야 하는 값

`.env.aws.example` 기준으로 아래 값들은 Git에 두지 않고 런타임 주입해야 합니다.

- `DB_URL`
- `DB_USER_NAME`
- `DB_USER_PASSWORD`
- `SPRING_KAFKA_BOOTSTRAP_SERVERS`
- `JWT_SECRET_KEY`
- `EUREKA_DEFAULT_ZONE` (Eureka 연동을 실제로 사용할 때만)

권장 저장 위치:

- AWS SSM Parameter Store
- AWS Secrets Manager
- ECS task definition secret injection 또는 EC2 환경변수 주입

### 4.2 AWS 네트워크 관점

이 서비스는 아래 연결이 필요합니다.

- PostgreSQL 접속 가능
- Kafka 또는 MSK bootstrap 서버 접속 가능
- Eureka 서버 등록 가능
- Config Server 접근 가능

권장 방향:

- 애플리케이션 간 통신은 Private Subnet 또는 내부 DNS 사용
- DB / Kafka / Eureka / Config 모두 내부 주소 사용 권장
- 배치 스케줄러가 반드시 단일 실행되도록 배포 토폴로지 검토 필요

### 4.3 AWS에서 자주 확인할 항목

- `server.port=8085` 로 서비스 포트가 맞는지
- ALB 또는 Target Group이 `8085`를 바라보는지
- Eureka 등록 hostname/ip 설정이 현재 배포 방식과 맞는지
- Kafka bootstrap 주소가 VPC 내부에서 해석되는지
- Config Server 또는 Eureka를 외부 설정으로 붙일 경우, 해당 장애 시 기동 정책을 별도로 검토해야 하는지
- 월 정산 배치와 실패 재시도 배치가 다중 인스턴스에서 중복 실행되지 않는지


## 6. 도메인 개념

| 개념 | 설명 |
|---|---|
| `SettlementItem` | 에스크로 해제 1건. 정산 대상 금액·수수료·정산 금액(`Money`, 원)을 갖고 `UNASSIGNED`(정산 전) 또는 `ASSIGNED`(정산에 연결)이다 |
| `Settlement` | 판매자가 요청한 항목 묶음. 합계 금액, 상태(`PROCESSING`/`COMPLETED`/`FAILED`), 마지막 실패 사유를 갖는다 |
| `SettlementItems` | 항목 묶음. 요청 가능 여부(본인 항목, 정산 전, 금액 0 초과)와 합계를 판단한다 |
| `SettlementFeePolicy` | 수수료 정책. 정산 대상 금액의 10%, 원 미만 버림 |

지급 실패 사유(`PayoutFailureReason`):

| 사유 | 재시도 | 발생 |
|---|---|---|
| `INVALID_PAYOUT_AMOUNT` | 불가(수동) | payment가 요청을 400으로 거절 |
| `INTERNAL_ERROR` | 가능(자동) | 타임아웃, 연결 실패, 5xx 등 |
| 그 외(`WALLET_NOT_FOUND` 등) | 값에 따름 | 과거 데이터에만 남아 있음 |

## 7. 모듈 간 통신

| 방향 | 방식 | 내용 |
|---|---|---|
| payment → settlement | Kafka `payment.settlement-candidate-created` (DLQ `.dlq`) | 해제된 에스크로를 정산 후보로 알림 |
| settlement → payment | Feign `POST /internal/payments/settlement-payouts` | 정산금 입금 요청. `services.payment.url`, 연결 2초·읽기 10초 |
| payment → notification | Kafka `payment.seller-payout-result` | 입금이 일어났을 때 판매자 알림용 결과 |
| member → settlement | Feign `GET /internal/settlements/sellers/{sellerId}/withdrawal-summary` | 탈퇴 검사: 처리 중·실패 정산, 정산 가능 항목 유무 |

필수 환경변수: `SERVICES_PAYMENT_URL`.

## 8. HTTP API

모든 금액은 원 단위 정수다.

| API | 설명 |
|---|---|
| `GET /api/settlements/seller` | 정산 목록. 쿼리 `status`, `year`, `month`, `page`, `size` |
| `GET /api/settlements/seller/{settlementId}` | 정산 상세(포함된 항목) |
| `GET /api/settlements/seller/requestable-items` | 정산 요청 가능한 항목 |
| `POST /api/settlements/seller/requests` | 선택한 항목 정산 요청. 본문 `{"settlementItemIds": [...]}`. 201과 함께 지급 결과(`settlementStatus`, `lastFailureReason`) 반환 |
| `POST /api/settlements/seller/requests/all` | 정산 가능한 항목 전체 정산 요청 |
| `POST /api/settlements/failed-payout/manual-retry` | `FAILED` 정산 수동 재지급. 본문 `{"settlementId": "..."}` |

오류 코드: `INVALID_INPUT_VALUE`(400), `SETTLEMENT_NOT_FOUND`·`SETTLEMENT_ITEM_NOT_FOUND`(404), `SETTLEMENT_ITEM_NOT_REQUESTABLE`·`NO_SETTLEMENT_ITEM`·`INVALID_SETTLEMENT_STATE`·`MANUAL_RETRY_NOT_ALLOWED`(409).

## 9. 운영 시 참고

- 정산 요청 응답은 payment 호출 결과까지 기다린다. payment가 내려가 있으면 정산은 `FAILED`(재시도 가능)가 되고 스케줄러가 다시 지급한다.
- `FAILED` 정산이 있으면 판매자는 탈퇴할 수 없다.
- 스케줄러 설정: `settlement.batch.payout-recovery.cron`(기본 10분), `.zone`.
- 정산하지 않은 항목은 소멸하지 않는다. 판매자가 요청할 때까지 보관한다.
