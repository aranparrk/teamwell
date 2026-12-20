# 백엔드 개발용 시드 계정과 토큰

로그인 API가 없어도 내 역할의 토큰으로 API를 만들고 시험할 수 있게 하는 개발용 기능입니다.
**내 PC(local 프로필)에서만 켜집니다.** 배포 서버와 CI에서는 꺼져 있고, 테스트로 확인합니다(`DevFeaturesDisabledTest`).

## 1. 켜기

저장소 루트의 `.env`에 한 줄을 넣습니다(`.env.example`에 빈 칸이 있습니다).

```properties
SPRING_PROFILES_ACTIVE=local
```

백엔드를 IntelliJ나 `./gradlew bootRun`으로 다시 켜면 로그에 `The following 1 profile is active: "local"`이 나옵니다.
이때 Flyway가 `db/seed-local/R__local_seed.sql`을 실행해 아래 가짜 데이터를 넣습니다. 이미 있으면 건너뜁니다.

> `docker compose`로 백엔드 컨테이너를 띄우는 경우는 아직 지원하지 않습니다. 백엔드는 IntelliJ나 `./gradlew bootRun`으로 켜 주세요.

## 2. 시드 계정

모든 계정의 비밀번호는 `teamwell-local-pass`입니다. 모든 값은 가짜입니다.

| 역할 | 이메일 | 사번 | 이름 |
| --- | --- | --- | --- |
| 운영자 `OPERATOR` | `operator@teamwell.test` | 없음 | 없음 |
| 인사 담당자 `COMPANY_ADMIN` | `hr@teamwell.test` | TEST-0001 | 테스트인사 |
| 보건 담당자 `HEALTH_MANAGER` | `health@teamwell.test` | TEST-0002 | 테스트보건 |
| 임직원 `EMPLOYEE` | `employee1@teamwell.test` | TEST-0003 | 테스트직원일 |
| 임직원 `EMPLOYEE` | `employee2@teamwell.test` | TEST-0004 | 테스트직원이 |

- 기업: `테스트기업(가짜)`, 사업자등록번호 `0000000001`, 기업코드 `TW-0000-TEST`
- 운영자를 뺀 4명은 명부 9개 칸(사번, 이름, 휴대전화, 업무 이메일, 생년월일, 성별, 부서, 직급, 입사일)이 모두 채워져 있습니다.
- 4명 모두 올해 정기검진(`REGULAR`) 대상이고 마감일은 올해 12월 31일입니다.

## 3. 개발용 토큰 받기

`POST /api/v1/dev/tokens`에 시드 계정 이메일을 보내면 비밀번호 없이 Access Token을 줍니다.

```bash
curl -X POST http://localhost:8080/api/v1/dev/tokens \
  -H "Content-Type: application/json" \
  -d '{"email": "health@teamwell.test"}'
```

```json
{ "accessToken": "eyJ...", "accountId": 3, "role": "HEALTH_MANAGER" }
```

`accountId`는 DB마다 다를 수 있습니다.

Swagger(`http://localhost:8080/swagger-ui.html`)에서도 "개발용 토큰 API"로 부를 수 있습니다.
받은 `accessToken`을 오른쪽 위 **Authorize**에 넣으면 이후 모든 요청에 붙습니다. 토큰은 15분 뒤 만료되니 다시 받으면 됩니다.

## 4. 테스트에서 가짜 로그인

JUnit에서는 토큰을 만들 필요 없이 `@WithAuthenticatedAccount`를 붙입니다.

```java
import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.support.WithAuthenticatedAccount;

@Test
@WithAuthenticatedAccount(accountId = 3, role = AccountRole.HEALTH_MANAGER)
void 보건_담당자는_목록을_본다() { ... }
```

- 컨트롤러의 `@AuthenticationPrincipal AuthenticatedAccount account`로 그 계정이 들어옵니다.
- 회사 ID는 넣지 않습니다. 서비스에서 `account.accountId()`로 계정을 찾아 소속 회사를 확인해야 합니다(BE-23).
  그래서 소속 검사까지 확인하려면 테스트에서 그 계정을 DB에 먼저 넣어야 합니다.
- 테스트는 기본으로 프로필 없이 돌기 때문에 시드 데이터가 없습니다. 시드가 필요한 테스트만 `@ActiveProfiles("local")`을 붙입니다.
