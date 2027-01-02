# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## 명령어

```bash
docker compose --env-file .env-local up -d postgres kafka redis   # 로컬 인프라
./gradlew :db-migration:bootRun                                  # Flyway 스키마 적용(+시드). 인프라 기동 후 최초 1회
./gradlew :product:bootRun                                       # 개별 서비스 로컬 실행
./gradlew :member:test                                           # 모듈 단위 테스트
./gradlew :member:test --tests "com.goods.member.SomeTest"       # 단일 테스트
```

- 환경변수는 `application.yml`에 기본값이 없고 전부 `${VAR}`다. 로컬 값은 루트 `.env-local`에 있고, `bootRun`과 `test`가 자동으로 읽는다(이미 설정된 환경변수는 덮어쓰지 않는다). IntelliJ에서 실행하면 Run Configuration의 환경변수 파일에 `.env-local`을 지정한다. 배포 값은 저장소에 두지 않는다.
- 새 환경변수를 yml에 추가하면 `.env-local`에도 같이 추가한다. 빠지면 기동에 실패한다.
- 로컬 Postgres 컨테이너는 호스트 5433 포트를 쓴다(`DB_PORT`). 호스트에 설치된 PostgreSQL과 5432가 충돌하기 때문이다. Kafka는 호스트에서 `localhost:29092`로 접속한다(9092는 컨테이너 내부용).
- 테스트는 H2가 아니라 로컬 Postgres를 쓴다. 인프라 기동과 `db-migration` 실행이 선행되어야 한다. 시드 데이터가 있어도 통과해야 하므로, 테스트는 자기가 만든 데이터(예: 테스트 카테고리)로 범위를 좁혀 검증한다.
- Jenkins는 변경된 모듈만 감지해 빌드·배포한다. `common*` 모듈이나 루트 `build.gradle`을 바꾸면 의존하는 서비스까지 다시 빌드된다.

## 작업 분담

- 요구사항 분석, 설계, 정책 결정, 리뷰는 메인 세션(Opus)이 한다. 결정할 것은 구현 전에 사용자에게 확인받는다.
- 계획이 확정되면 코드와 테스트 작성은 `code-writer` 서브에이전트(Sonnet)에 작업 단위 하나씩 맡긴다. 몇 줄짜리 수정은 메인 세션이 직접 한다.
- 맡길 때는 대상 모듈과 파일, 결정된 정책과 이유, 바꿀 동작, 하지 않을 것, 완료 조건(테스트)을 적는다. 서브에이전트는 이 대화와 메모리를 보지 못한다.
- `code-writer`가 결정이 필요하다고 보고하면 메인 세션이 사용자와 정한 뒤 다시 맡긴다.
- 구현이 끝나면 메인 세션이 diff를 계획과 대조해 검토하고 사용자에게 보고한다.

## 아키텍처

- 각 서비스의 계층 방향은 `presentation → application → domain ← infrastructure`. 패키지 루트는 `com.goods.{module}`.
- 비즈니스 로직은 Entity(Fat Domain)에 두고, Service는 오케스트레이션만 담당한다. 상세 규칙은 `.claude/rules/java-oop.md`, 설계 판단은 `oop-principles` 스킬. 모듈·도메인 단위 리팩터링은 그 스킬의 `references/refactoring-workflow.md` 순서를 따른다.
- Java 클래스·record·enum을 만들거나 Service·도메인 코드를 고칠 때는 `orchestrator-domain-design` 스킬을 먼저 읽고, 끝내기 전에 그 스킬의 점검 스크립트를 실행한다. 원칙: Service는 호출만, 행동은 도메인에, 새 타입은 행동이 있을 때만(행동 없는 껍데기 record 금지), 클래스 안에 클래스 금지.
- 서비스 간 통신: 응답 결과에 따라 다음 로직이 달라지면 Feign(동기), 단순 후처리·통지면 Kafka(비동기, fire-and-forget).
- 서비스는 독립 배포되는 MSA다. 다른 서비스의 코드를 직접 import하지 않고 Feign/Kafka로만 통신한다.
- 인증(JWT)은 `gateway`에서 처리하고, 라우팅은 `gateway`에 정적으로 설정되어 있다. 서비스를 추가하면 라우팅도 함께 추가해야 한다.
- 경매 동작을 바꾸기 전에 `auction/docs/requirements.md`(경매 요구사항)를 먼저 읽는다.

## DB 스키마

- 스키마는 `db-migration` 모듈의 Flyway(`src/main/resources/db/migration`)가 단독으로 관리한다. 각 서비스는 `ddl-auto: validate`(ai는 `none`)라서, 엔티티를 바꾸면 마이그레이션 SQL을 같이 만들지 않는 한 서비스 기동이 실패한다.
- 서비스별로 별도 PostgreSQL 스키마를 쓴다 (`V7__create_cart_schema.sql` 등).

## 테스트

- 테스트 작성·리뷰 기준은 `writting-tests` 스킬을 따른다.
