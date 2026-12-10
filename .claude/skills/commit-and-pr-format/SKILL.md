---
name: commit-and-pr-format
description: goods-commerce-practice 저장소의 커밋 메시지와 PR 제목/본문 형식. git commit을 실행하기 전, 커밋 메시지를 작성·수정(amend)할 때, PR을 생성하거나 PR 설명을 쓸 때, PR을 머지하거나 다 쓴 브랜치를 정리할 때 반드시 이 스킬을 먼저 사용한다. 사용자가 "커밋해줘", "커밋 메시지 써줘", "PR 올려줘", "변경사항 정리해서 올려줘", "PR 머지해줘"처럼 형식을 언급하지 않아도 커밋이나 PR이 만들어지는 작업이면 적용한다.
---

# 커밋 & PR 형식

이 저장소의 커밋 이력은 일정한 형식을 따른다. 형식이 맞아야 `git log`만으로 무엇이 왜 바뀌었는지 모듈 단위로 추적할 수 있다. 기억에 의존하지 말고 매번 이 문서를 기준으로 작성한다.

## 커밋 메시지

```
<type>(<scope>): <한국어 요약>

<왜 이 변경이 필요했는지 — 문제/배경 한두 문장>
- <구체적인 변경 1>
- <구체적인 변경 2>
```

### type
| type | 언제 |
|---|---|
| `feat` | 새 기능, 새 설정 추가 (예: 헬스체크 추가) |
| `fix` | 잘못 동작하던 것을 고침 (버그, 잘못된 설정값) |
| `refactor` | 동작 변화 없는 구조 변경 (패키지명, 모듈 통합) |
| `chore` | 빌드/설정/의존성/불필요 파일 삭제 등 |
| `docs` | 문서만 변경 |
| `test` | 테스트만 추가/수정 |

의존성 버전 변경은 `chore(deps)`를 쓴다.

### scope
변경이 속한 모듈 이름을 쓴다. Gradle 모듈: `product`, `cart`, `member`, `order`, `payment`, `settlement`, `notification`, `gateway`, `common`, `db-migration`, `auction`, `ai`, `common-messaging`, `common-monitoring`.
그 외 자주 쓰는 scope: `infra`(docker-compose 등), `jenkins`(Jenkinsfile/CI), `config`(여러 서비스 설정), `deps`.
여러 모듈에 걸친 전역 변경이라 하나로 고를 수 없으면 scope를 생략한다 (`refactor: 전체 모듈 패키지를 com.goods로 통일`).

### 요약 줄
- 한국어, 마침표 없음, 무엇을 했는지 한 줄로.
- 결과 중심으로 쓴다: "~ 수정", "~ 추가", "~ 제거", "~로 통일", "~ 버그 수정".

### 본문
- 첫 줄(들): **왜** 바꿨는지. 어떤 문제가 있었는지, 어떤 불일치가 있었는지. 코드 diff로는 알 수 없는 정보이므로 가장 중요하다.
- 이어서 `- ` bullet로 **무엇을** 바꿨는지. 파일/클래스/설정 키 이름을 구체적으로, 필요하면 `A → B` 형태로.
- 변경이 아주 사소해 이유가 요약 줄로 충분하면 본문을 생략해도 된다.
- `Co-Authored-By` 같은 트레일러는 붙이지 않는다 (사용자 결정).

### 예시
```
fix(infra): member 서비스 AWS 자격증명 변수명 및 prod 프로필 설정 수정

docker-compose.yml member 서비스에 AWS_ACCESS_KEY_ID/AWS_SECRET_ACCESS_KEY와 SPRING_PROFILES_ACTIVE: prod가 잘못 선언되어 다른 서비스와 불일치.
- AWS_ACCESS_KEY_ID → AWS_ACCESS_KEY, AWS_SECRET_ACCESS_KEY → AWS_SECRET_KEY로 통일
- SPRING_PROFILES_ACTIVE: prod 제거 (application-prod.yml 삭제로 무의미)
```

```
refactor(cart): 패키지명 cartservice → cart로 통일

com.goods.cartservice가 다른 서비스의 com.goods.{module} 패턴과 불일치.
- 전체 Java 파일 패키지 선언 및 import 변경
- 디렉토리 경로 com/goods/cartservice → com/goods/cart 이동
```

### 커밋 단위
한 커밋에는 하나의 논리적 변경만 담는다. 서로 다른 모듈의 서로 다른 이유의 변경이 섞여 있으면, 커밋하기 전에 나눌지 사용자에게 제안한다. 같은 이유로 여러 모듈을 고친 경우(예: 여러 Dockerfile에서 같은 설정 제거)는 한 커밋이 자연스럽다.

### 커밋 절차
1. `git status`, `git diff`(스테이징 포함)로 실제 변경 내용을 확인한다. 메시지는 대화 기억이 아니라 diff에 근거해 쓴다.
2. 의도한 파일만 이름을 지정해 스테이징한다. `.env`, `settings.local.json` 등 비밀이 담길 수 있는 파일은 제외한다.
3. 메시지는 줄바꿈이 깨지지 않도록 heredoc으로 전달한다:
   ```bash
   git commit -F - <<'EOF'
   fix(scope): 요약

   이유.
   - 변경
   EOF
   ```

## 브랜치 이름
`<종류>/<kebab-case-설명>` — 예: `feature/kafka-infra-consolidation`, `fix/jenkins-deploy-optimization`. 종류는 `feature`, `fix`, `refactor`, `chore` 중에서 고른다.

## PR

### 제목
`<type>: <한국어 요약>` — 커밋 요약 줄과 같은 규칙이되 scope는 생략한다. PR 전체를 대표하는 type을 고른다.

### 본문
```markdown
## Summary
<PR 전체를 한두 문장으로 요약>

## 변경 사항
- <새로 생성하거나 변경한 것 1 — 파일/클래스/설정 이름을 구체적으로>
- <생성·변경한 것 2>

## 변경 이유
- <왜 생성·변경했는지 — 어떤 문제나 불일치가 있었는지>

## 테스트
- <실제로 수행한 테스트와 결과 요약 (예: ./gradlew :payment:build 통과)>
```

- 네 섹션 모두 커밋 단위가 아니라 PR 전체 관점에서 정리한다.
- **변경 사항**은 "무엇을", **변경 이유**는 "왜"를 담는다. 리뷰어가 diff를 열기 전에 의도를 파악할 수 있도록 이유를 사항과 섞지 말고 따로 쓴다.
- **테스트**에는 이번 작업에서 실제로 실행한 것만 적는다. 하지 않은 테스트를 한 것처럼 쓰면 리뷰어가 잘못 신뢰하게 된다. 하지 않은 테스트나 미확인 항목은 적지 않는다.
- Claude 생성 표시 줄은 붙이지 않는다 (커밋과 동일하게 트레일러 없이).
- 본문은 `gh pr create --title "..." --body-file -` 와 heredoc으로 전달한다.

## PR 머지와 브랜치 정리

### 머지
- 사용자가 요청할 때만 머지한다.
- 확인한 커밋만 머지되도록 헤드를 고정하고, 커밋 이력을 보존하는 머지 커밋으로 합친다:
  `gh pr merge <번호> --merge --match-head-commit <확인한 헤드 SHA>`
- CI가 없는 저장소이므로, 머지 전에 PR 상태(`gh pr view <번호> --json state,mergeStateStatus,headRefOid`)를 확인하고 검증하지 않은 항목은 보고할 때 밝힌다.

### 다 쓴 브랜치 정리 (로컬·원격 모두)
브랜치를 다 쓰면(PR 머지 완료 등) 같은 흐름에서 **로컬과 원격 브랜치를 모두 삭제**한다. 머지된 브랜치가 쌓이지 않게 하려는 사용자 결정이다.
1. 지우기 전에 main에 완전히 포함됐는지 확인한다: `git fetch --prune origin` 후 `git merge-base --is-ancestor <브랜치> origin/main`.
2. 다른 작업 공간이 그 브랜치를 체크아웃해 쓰고 있지 않은지 `git worktree list`로 확인한다. 쓰고 있으면 지우지 말고 사용자에게 알린다.
3. 원격 삭제: `git push origin --delete <브랜치>`. `gh pr merge --delete-branch`는 로컬 체크아웃을 기본 브랜치로 바꾸려 해 다른 작업 공간을 건드릴 수 있으므로 쓰지 않는다.
4. 로컬 삭제: `git branch -d <브랜치>`. 머지되지 않았다고 거부되면 `-D`로 우회하지 말고 이유를 확인한다. 워크트리로 작업했다면 워크트리도 제거한다.
5. 지운 브랜치와 남은 브랜치(`git branch -a`)를 보고한다.
