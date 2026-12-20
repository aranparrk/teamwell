---
name: teamwell-coding-convention
description: Use when writing, editing, or reviewing code, commits, branches or PRs in the TeamWell repository (aranparrk/teamwell): team coding convention v1.6.
---

# TeamWell 코딩 컨벤션: AI 작업 지침 v1.6

- 개정일: 2026-12-18. 규칙 ID·수준·의미는 노션 01~06과 같다. 버전별 변경 내역은 노션 "업데이트 사항"을 본다. (스킬용 축약본: 예시 코드는 노션 04 "예시 보기"에 있다.)
- 서비스: TeamWell, AI 기반 근로자 건강검진 사후관리 업무 지원 서비스. 5인 팀이 기능 브랜치로 병렬 개발한다.
- 스택: React 19 + Vite + JavaScript(JSX, Node 24, npm) + styled-components 6.7.0 + lucide-react, Java 21 + Spring Boot 4.2(Gradle Wrapper), Python 3.13 + FastAPI(Conda 환경 `teamwell-ai`), MySQL 8.4 + Flyway, Docker Compose. Vector DB는 MongoDB Atlas(클라우드, 접속 정보는 `.env`로 관리). 기술 스택 v0.1에 있고 아직 develop에 없는 것: React Router, Axios, Spring Security·JWT·OAuth2(Google만), Scheduler, WebSocket, LLM·Embedding·RAG·Hybrid Search·Agent·PDF 처리·개인정보 제거, AWS. 이 기술을 처음 넣을 때도 아래 규칙을 따르고, 새 의존성은 승인을 받는다(COM-05).
- 프론트 언어는 JavaScript다(12/14 팀 결정, `.jsx`/`.js`). TypeScript 파일(`.ts`, `.tsx`, `tsconfig.json`)을 만들지 않는다.
- 수준: MUST는 반드시 지킨다. SHOULD는 기본으로 따르되 이유가 있으면 다른 방식을 쓰고 보고한다. "미정" 항목은 임의로 정하지 않는다. 아래 "아직 정하지 않은 것"에 "그전까지" 방식이 있으면 그대로 따르고, 없을 때만 사용자에게 묻는다.
- 문법·프레임워크 필수 조건, 보안·데이터 보호, 실패 은폐 금지에는 예외가 없다.

## 작업 순서

1. 작업 전 (AI-01, MUST): 이 파일, 관련 요구사항, 기존 저장소 구조를 확인한다. 읽지 못한 규칙이나 문서를 확인했다고 말하지 않는다.
2. 작업 중: 아래 공통·기술별 규칙을 지킨다.
3. 작업 후 (AI-03, MUST): 주요 변경, 실행한 검증, 실행하지 않은 검증을 구분해 보고한다. 실행하지 않은 테스트를 성공으로 보고하지 않는다.

## 프로젝트 지도

주요 폴더: `frontend/`(React, `src/components`·`layouts`·`theme`·`index.css`), `backend/`(Spring Boot, `global/config`·`global/error`, `resources/db/migration` Flyway V1~V4), `teamwell-ai/`(FastAPI), `.github/`(CI, 테스트 결과 → 시트), `compose.yaml`, `.env.example`.

- 호출 관계: React(5173) → `/api` 프록시 → Spring Boot(8080) → FastAPI(8000). 배포에서는 nginx가 화면 파일을 주고 API·WebSocket 요청을 Spring Boot로 넘긴다(시스템 아키텍처 v0.2). Spring Boot → MySQL(호스트에서 접속할 때 포트 3307).
- 프론트는 FastAPI를 직접 호출하지 않는다고 가정한다. 다른 구조가 필요하면 먼저 묻는다.

### 실행과 확인 명령

- 전체 실행 `docker compose up -d`, 프론트 검사(`frontend/`) `npm run lint`·`npm test`·`npm run build`, 백엔드 테스트(`backend/`) `docker compose up -d --wait mysql` 후 `./gradlew test`, AI 테스트(`teamwell-ai/`) `python -m pytest`, API 문서 `http://localhost:8080/swagger-ui.html`. 그 밖의 명령은 노션 "개발환경 세팅"을 본다.

### 저장소 작업 주의 (기존 규칙 적용)

- 의존성 추가 (COM-05): 먼저 승인을 받는다. 프론트는 `package.json`과 `package-lock.json`을 함께 커밋하고, AI는 서버 실행용은 `requirements.txt`, 테스트용은 `requirements-dev.txt`를 갱신한다. PR 설명에 라이브러리 이름과 추가 이유를 한 줄 적는다.
- DB 변경 (COM-05, COM-09): `backend/src/main/resources/db/migration/`에 다음 번호의 새 Flyway SQL 파일(현재 V4까지 있음)을 추가한다. 이미 있는 마이그레이션 파일은 수정하지 않는다.
- AI 모듈 추가: `teamwell-ai`에 새 `.py` 모듈이나 폴더를 만들면 `teamwell-ai/Dockerfile`의 `COPY`를 확인한다. 현재는 `main.py`만 이미지에 복사된다.
- 환경변수 (COM-08): `.env`는 읽거나 수정하거나 커밋하지 않는다. 새 키가 필요하면 `.env.example`에 빈 값으로 추가하고 사용자에게 알린다.
- 공통 파일 (COM-05): `frontend/src/components/`, `layouts/`, `theme/`, `index.css`, `backend/.../global/`, `.github/`는 여러 사람이 쓰는 공통 파일이다. 고쳐야 하면 먼저 이유와 영향을 설명하고 승인을 받는다.

## 공통 규칙

| ID | 수준 | 규칙 |
|---|---|---|
| COM-01 | MUST | 자체 식별자는 의미 있는 영문과 업무 용어집 표기를 쓴다. 용어집에 없는 업무 용어는 후보를 제시하고 사용자 확인을 받는다. 외부 계약·생성 코드는 제외. |
| COM-02 | MUST | 저장소의 formatter/linter/EditorConfig 설정을 따른다. 변경한 파일의 변경한 범위만 포맷한다. 파일 전체 재포맷 금지(프론트 저장 시 자동 정렬은 아래 "서식과 파일명" 참고). |
| COM-04 | SHOULD | 구현 전 같은 책임의 기존 코드를 찾아 재사용을 검토한다. 모양만 비슷한 코드를 억지로 합치지 않는다. 프론트 화면은 새 UI를 만들기 전에 `src/components/`(display: DataTable, StatCard, StatusBadge, Card, Chart 등 / feedback: Alert, Modal, ConfirmDialog, Toast, EmptyState 등 / form: Button, Input, Select, FormField, Checkbox, DatePicker, FileUpload 등 / layout: PageHeader, AppHeader, Sidebar / navigation: Tabs, Pagination, Breadcrumb, Dropdown)와 `src/layouts/`(AppLayout, AuthLayout)를 먼저 쓴다. 미리보기는 `npm run dev` 첫 화면(`src/App.jsx`)에 있다. |
| COM-05 | MUST | 요청받은 범위만 구현한다. 아래 변경이 필요하면 먼저 이유와 영향을 설명하고 승인을 받는다: 새 의존성 추가, 공통 파일·설정 변경, API·DB 계약 변경, 다른 기능 폴더 수정. |
| COM-06 | SHOULD | 책임을 명확히 하고 필요 이상의 계층·추상화를 만들지 않는다. |
| COM-07 | MUST | 예외를 삼키거나 성공으로 위장하지 않는다. 처리할 수 없으면 상위로 전달하거나 명시적 실패로 바꾼다. fallback은 조건과 근거를 주석으로 남긴다. |
| COM-08 | MUST | 실제 개인정보·건강정보·비밀값을 소스, 테스트, 로그에 넣지 않는다. 테스트 데이터는 명백한 가짜 값을 쓰고 실제 형식의 주민등록번호는 생성하지 않는다. 비밀값과 API 키는 환경변수로 읽고 하드코딩하지 않는다. 건강정보가 담길 수 있는 요청·프롬프트·LLM 응답은 로그에 원문으로 남기지 않는다. |
| COM-09 | MUST | 작업과 무관한 파일·코드의 서식·이름·구조·동작을 바꾸지 않는다. lock 파일과 생성 파일은 직접 수정하지 않는다. |

## Git (팀 문서 "Git 브랜치 전략" 요약)

- 사용자가 요청하지 않으면 commit, push, 브랜치 생성·삭제를 하지 않는다 (COM-09).
- main, develop에는 직접 commit·push하지 않는다. 작업 브랜치는 최신 develop에서 만들고 PR로 develop에 병합한다. develop 병합에는 박아란 승인이 필요하다.
- 브랜치명: `작업유형/이슈번호-작업명` (예: `feature/12-company-registration`). 작업유형은 feature, fix, refactor, chore, docs, test, design, perf.
- 커밋 메시지: `type: 한글 작업 내용 #이슈번호` (예: `feat: 기업 등록 API 구현 #12`). type은 feat, fix, refactor, design, chore, docs, test, perf (소문자). 커밋 하나에는 목적 하나.
- 스테이징은 관련 파일만 경로로 지정한다. `.env`, API 키, 비밀번호, JWT Secret, 실제 개인정보는 커밋하지 않는다 (COM-08).
- PR 본문은 관련 이슈(`Refs #12`), 변경 사항, 테스트(정상 동작, 예외 상황, 기존 기능 영향)를 쓰고, 실행하지 않은 테스트는 체크하지 않는다 (AI-03).
- develop으로 가는 PR마다 CI(`.github/workflows/ci.yml`)가 프론트 린트·테스트·빌드, 백엔드 테스트, AI 테스트를 자동으로 돌린다. 실패하면 원인을 고치고, 테스트를 지우거나 건너뛰게 바꿔서 통과시키지 않는다 (COM-07). CI 통과를 GitHub 병합 필수 조건으로 걸지는 컨벤션 항목이 아니다(12/18 결정). 검사가 실패(빨간 X)한 PR은 리뷰어가 병합하지 않는다.

## 테스트 (12/17 결정)

| 영역 | 도구 | 실행 | 파일 위치·이름 |
|---|---|---|---|
| 프론트 | Vitest + React Testing Library (jsdom) | `frontend/`에서 `npm test` | 대상 파일 옆 `*.test.js` / `*.test.jsx` (예: `components/form/Button.test.jsx`) |
| 백엔드 | JUnit 5 + Spring Boot Test | `backend/`에서 `./gradlew test` | `src/test/java/` 아래 같은 패키지, `EmployeeServiceTest.java` |
| AI | pytest | `teamwell-ai/`에서 `python -m pytest` | `teamwell-ai/tests/test_*.py` |

- 테스트 이름 앞에 테스트 명세서(구글 시트 "단위 테스트" 탭)의 테스트 ID를 붙인다. ID 형식은 `UT-{영역}-{도메인}-{번호}`다. 영역은 `BE`·`FE`·`AI`, 도메인은 `AUTH`·`OPS`·`CORP`·`EMP`·`HEALTH`, 여러 기능이 함께 쓰는 공통 코드는 `COMMON`, 번호는 영역·도메인마다 001부터 센다(예: `UT-BE-AUTH-001`). 도메인은 테스트가 검사하는 기능 기준으로 고른다(12/19 결정).
  - JUnit: `@DisplayName("UT-BE-COMMON-001 필수 입력이 비면 400 VALIDATION_FAILED와 칸별 오류를 준다")`
  - Vitest: `it("UT-FE-COMMON-001 loading이면 버튼을 막는다", ...)`
  - pytest: 함수 이름에 `-`를 쓸 수 없으므로 `record_property("test_id", "UT-AI-HEALTH-001")`을 부른다(경고가 한 줄 뜨지만 기록은 된다).
- 이유: develop에 병합되면 CI가 테스트 결과를 모아 시트에서 같은 ID 행을 찾아 실제 결과, 테스트 결과, 실행일, 실행 근거 칸을 채운다. 시트에 없는 ID나 ID 없는 테스트는 행을 새로 만들지 않고 실행 요약에만 나온다.
- 테스트 ID를 새로 지어내지 않는다. 시트에 행이 없으면 사용자에게 묻는다.
- 테스트 데이터는 명백한 가짜 값만 쓴다 (COM-08).

## 주석

| ID | 수준 | 규칙 |
|---|---|---|
| CMT-01 | MUST | 설명 주석은 한글로 쓴다. 기술 용어·식별자·도구 지시문은 원문 유지. |
| CMT-02 | MUST | 주석은 코드와 일치해야 한다. 확인하지 않은 보안·성능 보장이나 변경 이력을 쓰지 않는다. |
| CMT-03 | SHOULD | 코드 동작을 반복하지 말고 이유·제약·예외를 쓴다. 주석 처리한 옛 코드를 남기지 않는다. |
| CMT-04 | SHOULD | 호출자가 알아야 할 계약이 있는 주요 함수·클래스는 Javadoc/JSDoc/Docstring(큰따옴표 3개)으로 입력·출력·예외를 설명한다. |
| CMT-05 | SHOULD | TODO는 향후 작업, FIXME는 확인된 결함. 가능하면 이슈 번호를 붙인다. |

## 업무 용어집 (12/18 결정: 실제 DB 이름에 맞춤)

역할 이름은 "운영자, 인사 담당자, 보건 담당자, 임직원"이다(API 공통 설계 가이드 v0.1 7장, 12/18 확정). "보건관리자"는 "보건 담당자"로 바뀌었다. 영문 이름은 develop의 DB(Flyway V1~V4) 이름을 기준으로 한다. 용어집에 없는 새 업무 용어는 후보를 제시하고 사용자 확인을 받는다(COM-01).

| 한글 | 클래스 / JS·Java 변수 / Python·SQL 컬럼 | DB(테이블은 복수형, 역할은 ENUM) |
|---|---|---|
| 기업 | Company / company / company | `companies` |
| 임직원 | Employee / employee / employee | `employees`, 역할 `EMPLOYEE` |
| 인사 담당자 | CompanyAdmin / companyAdmin / company_admin | 역할 `COMPANY_ADMIN` |
| 보건 담당자 | HealthManager / healthManager / health_manager | 역할 `HEALTH_MANAGER` |
| 운영자 | Operator / operator / operator | 역할 `OPERATOR` |
| 건강검진(검진 대상 지정) | ExamAssignment / examAssignment / exam_assignment | `exam_assignments` |
| 검진 결과 제출 | ExamSubmission / examSubmission / exam_submission | `exam_submissions` |
| 검진 결과 항목 | ExamResultItem / examResultItem / exam_result_item | `exam_result_items` |
| 사후관리 건(대상자) | FollowUpCase / followUpCase / follow_up_case | `follow_up_cases` |
| 알림 | Notification / notification / notification | `notifications` |

- 건강검진은 `exam`, 사후관리는 `followUp`/`follow_up`을 앞에 붙인다. 이전 후보 `Checkup`, `CheckupResult`, `FollowUpTarget`, `CompanyManager`, `SystemAdmin`은 쓰지 않는다.
- 건강검진(exam)과 서버 상태 확인(health check)을 혼동하지 않는다.
- 약어 표기: Java·JS는 `RagService`, `RagPanel`, Python 클래스는 `RAGService`, 변수는 `rag_service`.

## 서식과 파일명

- 공통: UTF-8, LF, 파일 끝 개행, 줄 끝 공백 제거, 스페이스 들여쓰기.
- FE: 저장할 때 Prettier로 자동 정렬한다(12/17 결정). 설정은 저장소에 있다(PR #46, develop 병합): `frontend/.prettierrc`(2칸, 큰따옴표, 세미콜론, trailingComma all, 80자, LF), `prettier` 3.10.3 고정, 스크립트 `npm run format`(정렬)·`npm run format:check`(검사), `frontend/.vscode/settings.json`(Format On Save, 기본 포매터 Prettier). VS Code는 `frontend` 폴더를 열어야 이 설정이 적용된다. 12/18 develop 기준 `frontend` 전체가 Prettier 검사를 통과한다. 이유: 모든 PC가 같은 설정으로 정렬해야 사람마다 모양이 달라지지 않는다. 린트는 oxlint(`frontend/.oxlintrc.json`, `npm run lint`). AI가 만든 `.js`/`.jsx`도 이 설정에 맞춘다.
- FE 파일명: `EmployeeCard.jsx`, `useEmployee.js`, `formatDate.js`. 테스트 `*.test.js` / `*.test.jsx`.
- Java: 4칸, 여는 중괄호 같은 줄, IntelliJ 기본 포매터. 테스트 `EmployeeServiceTest.java`.
- Python: PEP 8 4칸. ruff 설정 파일이 저장소에 추가되면 그것을 따른다(12/18 기준 없음). 테스트 `test_*.py`.

## Frontend (React + JavaScript)

| ID | 수준 | 규칙 |
|---|---|---|
| FE-01 | MUST | 컴포넌트와 styled-components 이름은 PascalCase: `EmployeeDashboard`. |
| FE-02 | MUST | 함수·변수는 lowerCamelCase: `fetchEmployee`. |
| FE-03 | MUST | Custom Hook은 `use` + 대문자: `useEmployee`. Hook이 아닌 함수에 `use`를 붙이지 않는다. |
| FE-06 | MUST | 고정 상수는 UPPER_SNAKE_CASE: `MAX_FILE_SIZE`. 모든 const가 대상은 아니다. |
| FE-09 | MUST | Hook은 최상위에서만 호출한다. Props·State를 직접 변경하지 않고 새 값으로 갱신한다(`setItems((prev) => [...prev, item])`). |
| FE-10 | SHOULD | useMemo/useCallback은 필요할 때만 쓴다. |

### 스타일과 디자인 가이드 (조장 작성 `frontend/README.md`, `src/index.css` 디자인 가이드 v0.2)

- 컴포넌트 스타일은 styled-components(6.7.0)로 쓴다. 다른 스타일 라이브러리를 추가하지 않는다. 스타일 전용 props는 `$variant`처럼 `$`를 붙인다.
- 색·글꼴·글자 크기·줄 간격·간격·모서리·그림자·레이아웃은 `src/index.css`의 공통 변수(`--color-*`, `--font-*`, `--line-height-*`, `--space-*`, `--radius-*`, `--shadow-*`, `--layout-*`)를 먼저 쓴다. 새 값을 직접 적지 않는다. 공통 변수를 추가·수정해야 하면 먼저 묻는다 (COM-05).
- 글꼴: 한글 본문은 Noto Sans KR(`--font-family-base`), 숫자·통계·영문은 Inter(`--font-family-number`). 팀 확정.
- 아이콘: lucide-react와 공통 `Icon`을 쓴다. 아이콘만 있는 버튼은 `IconButton`의 `label`로 동작 이름을 준다.
- 라이트·다크 테마는 같은 의미 변수를 쓰고, 전환은 `ThemeProvider`의 Context로 한다.
- 상태는 색만으로 구분하지 않고 글자나 아이콘을 함께 표시한다. 일반 글자의 명도 대비는 4.5:1 이상.
- 직접 작성하는 CSS 클래스는 kebab-case.

### 화면 이동 (React Router)

| ID | 수준 | 규칙 |
|---|---|---|
| FE-11 | MUST | 화면 이동은 React Router로 한다. `import { Routes, Route, Link, useNavigate } from "react-router"`처럼 `react-router` 패키지에서 가져온다. 앱 안 이동에 `<a href>`나 `window.location`을 쓰지 않는다(외부 사이트 링크는 제외). 이유: 새로고침 없이 이동해야 로그인 상태와 화면 상태가 유지된다. |
| FE-12 | MUST | 라우트 목록은 한 파일에 모아 관리한다(처음 추가하는 PR에서 위치를 정하고, 그 뒤로는 공통 파일로 본다, COM-05). 로그인 이후 화면은 `AppLayout`을, 로그인·회원가입은 `AuthLayout`을 부모 라우트로 두고 자식 화면은 `<Outlet />`으로 그린다. 이유: 헤더·사이드바를 화면마다 다시 넣지 않는다. |

- 역할에 맞지 않는 화면은 보호 라우트에서 막고 `<Navigate>`로 보낸다. 단, 화면을 숨기는 것은 편의일 뿐이고 실제 권한 검사는 서버가 한다(API 공통 설계 가이드 7장). 메뉴·URL 구조는 IA 문서를 따른다.
- `react-router`는 아직 `package.json`에 없다(12/18 기준). 처음 넣는 사람이 승인을 받고 추가한다(COM-05).

### 서버 통신 (Axios)

| ID | 수준 | 규칙 |
|---|---|---|
| FE-13 | MUST | 서버 호출은 공통 Axios 인스턴스 하나(`axios.create({ baseURL: "/api" })`)로만 한다. 화면마다 `axios.create`나 `fetch`를 따로 만들지 않는다. 로그인 토큰 붙이기와 401(`AUTH_REQUIRED`) 처리는 이 인스턴스의 인터셉터 한 곳에서 한다. 이유: 주소·토큰·오류 처리가 한 군데 있어야 바꿀 때 한 번만 고친다. |
| FE-14 | MUST | API 호출은 컴포넌트 안에 직접 쓰지 않고 기능별 API 함수(`getEmployees`, `createEmployee`)로 뺀다. 실패하면 `error.response.data.error.code`로 분기하고 `error.message` 대신 서버가 준 `error.response.data.error.message`를 보여 준다. 빈 `catch`로 실패를 숨기지 않는다(COM-07). |

- 백엔드 API 주소는 `/api/v1/...`로 확정됐다(API 공통 설계 가이드 3장·10장). 공통 Axios 인스턴스의 `baseURL`은 `/api`로 두고 함수에서 `/v1/employees`처럼 부르거나, `baseURL`을 `/api/v1`로 둔다. 어느 쪽이든 한 곳에서만 정한다(FE-13).
- 주의(코드 작업, 결정 아님): develop의 `frontend/vite.config.js`는 아직 `/api`를 떼고 백엔드로 넘긴다(`rewrite` 줄). 백엔드 API를 처음 연결하기 전에 이 줄을 빼야 `/api/v1/...`이 백엔드에 그대로 간다. `vite.config.js`는 공통 파일이므로 고치기 전에 묻는다(COM-05).
- 로그인 토큰을 어디에 보관할지(메모리, 저장소, 쿠키)와 만료·갱신 방식은 AUTH 설계가 정한다. 그전까지: 토큰 보관 코드를 쓰기 전에 묻는다.
- `axios`는 아직 `package.json`에 없다(12/18 기준). 처음 넣는 사람이 승인을 받고 추가한다(COM-05).

### 상태와 Hook (useContext, useMemo, useCallback, Custom Hook)

| ID | 수준 | 규칙 |
|---|---|---|
| FE-15 | MUST | Context(`useContext`)에는 여러 화면이 함께 쓰는 값만 넣는다(로그인한 사용자·역할, 테마). 한 화면에서만 쓰는 값은 `useState`로 둔다. Context를 만들면 Provider와 `useXxx` Hook을 함께 만들고, Provider 밖에서 부르면 오류를 낸다(`src/theme/ThemeContext.js`의 `useTheme`과 같은 방식). 이유: 전역 값이 많아지면 어디서 바뀌는지 찾기 어렵고 화면이 불필요하게 다시 그려진다. |
| FE-16 | SHOULD | 같은 상태+효과 로직(예: 목록 불러오기의 로딩·오류·데이터)이 두 화면 이상에서 반복되면 Custom Hook(`useEmployees`)으로 뺀다. 상태가 없는 계산은 Hook이 아니라 일반 함수(`formatDate`)로 만든다. 이유: Hook은 상태를 가진 로직을 나눠 쓰려고 있는 것이다. |

- useMemo/useCallback(FE-10)을 쓰는 경우: 계산이 무거울 때(큰 목록 정렬·집계), `memo`로 감싼 자식에게 객체·함수를 넘길 때, 값이 `useEffect` 의존성 배열에 들어갈 때. 그 밖에는 쓰지 않는다. 이유: 필요 없는 곳에 쓰면 코드만 복잡해지고 빨라지지 않는다.

### 전역 스타일 (Global Style)

- 기술 스택의 Global Style(전역 스타일)은 지금 `src/index.css`가 맡는다(`main.jsx`에서 불러옴). 글꼴, 기본 글자색, 공통 변수는 여기에 있다.
- `createGlobalStyle`로 전역 스타일을 따로 만들지 않는다. 전역 스타일을 바꾸거나 `createGlobalStyle`을 도입해야 하면 공통 파일 변경이므로 먼저 묻는다(COM-05). 이유: 전역 스타일이 두 곳에 있으면 어느 쪽이 이기는지 헷갈린다.

## Backend (Java / Spring Boot)

| ID | 수준 | 규칙 |
|---|---|---|
| BE-01 | MUST | 클래스·인터페이스는 PascalCase: `EmployeeService`. |
| BE-02 | MUST | 메서드·변수는 lowerCamelCase: `findEmployee`. |
| BE-03 | MUST | 패키지는 소문자, 밑줄 없음: `employee`. |
| BE-04 | MUST | 내용까지 불변인 static final 상수는 UPPER_SNAKE_CASE: `MAX_RETRY_COUNT`. |
| BE-05 | MUST | 최상위 public 타입 이름과 파일명을 일치시킨다. |
| BE-07 | SHOULD | 사용하지 않는 import와 wildcard import를 쓰지 않는다. |
| BE-08 | SHOULD | 의미가 불명확한 업무 값은 상수나 Enum으로 표현한다. |
| BE-09 | MUST | `@RestController` 클래스에는 Swagger 설명용 `@Tag(name, description)`을 붙인다. `name`은 `"<업무 용어> API"`(예: `"임직원 API"`), `description`은 이 컨트롤러가 제공하는 기능을 쉼표로 나열한다(예: `"임직원 등록, 임직원 목록 조회"`). 컨트롤러 하나에 `@Tag` 하나. |
| BE-10 | MUST | 요청을 처리하는 모든 메서드(`@GetMapping`, `@PostMapping`, `@PutMapping`, `@PatchMapping`, `@DeleteMapping`, `@RequestMapping`)에 `@Operation(summary, description)`을 붙인다. `summary`는 짧은 명사형(예: `"임직원 등록"`), `description`은 실제 동작을 설명하는 한 문장(`~합니다.`)으로 쓴다. 기능을 바꾸면 설명도 함께 고친다(CMT-02). 설명과 예시 값에 실제 개인정보·건강정보를 넣지 않는다(COM-08). |
| BE-11 | MUST | 요청 DTO(`@RequestBody`로 받는 클래스)의 입력 제약은 Bean Validation 어노테이션(`jakarta.validation.constraints.*`)으로 필드에 선언하고, 컨트롤러 파라미터에는 `@Valid @RequestBody`로 받는다. 제약 값(필수 여부, 길이 등)은 ERD 컬럼 정의(`NOT NULL`, `VARCHAR(n)`)와 요구사항에 맞춘다. 근거가 없는 제약 값을 지어내지 말고 모르면 묻는다. 서비스 코드에서 같은 입력 검사를 `if`로 반복하지 않는다(업무 규칙 검사는 제외). |
| BE-12 | MUST | DTO 클래스 이름은 줄임말 없이 요청은 `~Request`, 응답은 `~Response`로 끝낸다(예: `EmployeeCreateRequest`, `EmployeeResponse`). `ReqDto`, `ResDto`, `Dto` 같은 줄임말을 쓰지 않는다. (12/17 결정) |
| BE-13 | MUST | 요청·응답 DTO의 모든 필드에 `@Schema(description, example)`을 붙인다. `description`은 한글로 뜻을 쓰고, `example`은 명백한 가짜 값을 쓴다(COM-08). (12/18 결정) |
| BE-14 | MUST(조건부) | 그 API에서만 나는 실패가 있으면, 즉 코드에서 `BusinessException`을 `ErrorCode`와 함께 던지면 그 상태 코드를 `@ApiResponse(responseCode, description)`로 적는다(예: 404 `RESOURCE_NOT_FOUND`, 409 `INVALID_STATE`). 200 성공 응답과 400·401·403·500 같은 공통 오류는 적지 않는다. 이유: 성공 모양은 Swagger가 자동으로 보여 주고, 공통 오류는 공통 오류 응답 문서에 한 번만 설명한다. (12/18 결정) |
| BE-15 | MUST | 요청·응답 DTO는 Java `record`로 만든다. Entity는 `record`로 만들지 않는다(JPA Entity는 기본 생성자와 값 변경이 필요하다). 이유: DTO는 한 번 만들어지면 값이 바뀌지 않는다. (12/18 결정) |
| BE-16 | MUST | 오류 응답의 `message`는 화면에 그대로 보여 줄 한국어 문장으로 쓴다. 제약 어노테이션의 `message`(예: `@NotBlank(message = "사번을 입력해 주세요.")`)와 `BusinessException`의 문구가 대상이다. 로그인 실패는 이메일과 비밀번호 중 무엇이 틀렸는지 말하지 않는다(`INVALID_CREDENTIALS` 기본 문구). 문구에 실제 개인정보·건강정보나 내부 정보(SQL, 경로)를 넣지 않는다. (12/18 결정) |
| BE-17 | MUST | 모든 `@RestController` 클래스에 `@Validated`를 붙인다. 이유: 붙여도 손해가 없고, 나중에 `@RequestParam`·`@PathVariable`에 검사를 추가했을 때 빠뜨리지 않는다. 검사 실패는 공통 핸들러가 400 `VALIDATION_FAILED`로 바꾼다. (12/18 결정) |
| BE-18 | MUST | 쿼리 값(`@RequestParam`, 예: `?status=`, `?page=`)에는 `@Parameter(description, example)`을 붙인다. ID 경로 값(`@PathVariable`, 예: `submissionId`)에는 붙이지 않는다. 이유: 쿼리 값은 무엇을 넣어야 하는지 Swagger에서 설명이 필요하지만, ID는 이름만으로 뜻이 분명하다. (12/18 결정) |

### 컨트롤러·DTO 작성 요령 (BE-09~18)

컨트롤러에는 `@Tag`·`@Validated`·`@RestController`·`@RequestMapping("/api/v1/...")`를 붙이고, 메서드마다 `@Operation`, 자체 실패가 있으면 `@ApiResponse`, 요청은 `@Valid @RequestBody`, 쿼리 값은 `@Parameter`를 붙인다. 요청 DTO는 `record`로 만들고 필드마다 `@Schema(description, example)`와 ERD 컬럼에 맞춘 제약(`@NotBlank(message = "사번을 입력해 주세요.")`, `@Size(max = 50, ...)`)을 단다. record는 값을 `request.employeeNo()`처럼 읽는다. 전체 예시는 노션 04 "예시 보기".

### API 주소 (API 공통 설계 가이드 3장·10장, 12/18 확정)

- 모든 백엔드 API는 `/api/v1`로 시작한다. 주소는 다루는 데이터(리소스) 이름으로 짓는다: 소문자 복수형, 여러 단어는 kebab-case(`/api/v1/follow-up-cases`), 경로 변수는 lowerCamelCase(`{employeeId}`).
- 주소에 역할 이름(`/corp/`, `/health/`, `/emp/` 등)을 넣지 않는다. 예외는 운영자 API 하나로, 모든 기업을 다루는 관리 영역이라 `/api/v1/ops/` 아래에 둔다. 대시보드는 `/api/v1/dashboards/corp`, `/api/v1/dashboards/health`, `/api/v1/dashboards/me`(임직원 본인)이고 운영자는 `/ops/dashboard/...`를 쓴다. 누가 부를 수 있는지는 주소가 아니라 서버 권한 검사로 정한다(BE-22·BE-23).
- 성별(`gender`) 값은 `MALE`, `FEMALE` 두 개만 받는다. DB 칸은 `VARCHAR(20)`이라 요청 DTO 검증(BE-11)에서 다른 값을 400 `VALIDATION_FAILED`로 막는다. 엑셀 업로드의 한글 값(남/여)은 서버가 이 값으로 바꾼다.

### 오류 응답 (develop `global/error`, API 공통 설계 가이드 v0.1 5장)

PR #42(12/17 병합)로 공통 오류 응답이 develop에 들어왔다. 실패 응답은 모두 아래 형식이다.

```json
{ "error": { "code": "VALIDATION_FAILED", "message": "입력값을 확인해 주세요.", "fieldErrors": [ { "field": "employeeNo", "message": "..." } ] } }
```

- 입력값 검증 실패(`@Valid` 실패)는 `GlobalExceptionHandler`가 자동으로 400 `VALIDATION_FAILED` + `fieldErrors`로 바꾼다. 컨트롤러에서 따로 처리하지 않는다.
- 업무 규칙 위반은 서비스에서 `throw new BusinessException(ErrorCode.INVALID_STATE, "안내 발송 후에는 지정을 취소할 수 없습니다.");`처럼 던진다. 문구를 생략하면 `ErrorCode`의 기본 문구가 나간다.
- 쓸 수 있는 코드: `VALIDATION_FAILED`(400), `INVALID_CREDENTIALS`·`AUTH_REQUIRED`(401), `FORBIDDEN`(403), `RESOURCE_NOT_FOUND`(404), `DUPLICATE_RESOURCE`·`INVALID_STATE`(409), `FILE_TOO_LARGE`(413), `UNSUPPORTED_MEDIA_TYPE`(415), `RATE_LIMITED`(429), `INTERNAL_ERROR`(500), `SERVICE_UNAVAILABLE`(503).
- 컨트롤러마다 따로 `@ExceptionHandler`·`@RestControllerAdvice`나 다른 모양의 오류 응답을 만들지 않는다. 새 `ErrorCode`가 필요하거나 형식을 바꿔야 하면 공통 파일 변경이므로 먼저 묻는다 (COM-05). 가이드 원문: "공통 코드 또는 오류 형식 자체 변경은 합의한다."
- 예상하지 못한 예외는 500 `INTERNAL_ERROR`로 바뀌고 로그에만 남는다. 응답에 SQL, 내부 경로, 스택, 토큰 원문을 넣지 않는다.

### Swagger (develop 반영)

- `springdoc-openapi-starter-webmvc-ui` 3.3.0과 `spring-boot-starter-validation`이 `build.gradle`에 있다(PR #42). `@Tag`·`@Operation`·`@Valid`를 바로 쓸 수 있다.
- 주소: `http://localhost:8080/swagger-ui.html`, 문서 JSON `/v3/api-docs`. 오른쪽 위 Authorize에 로그인 토큰(Bearer)을 넣으면 모든 요청에 붙는다(`global/config/OpenApiConfig`).
- 켜고 끄기: 환경변수 `SWAGGER_ENABLED`(기본 true). 배포 환경에서는 `SWAGGER_ENABLED=false`로 끈다.

### 데이터 접근 (Spring Data JPA)

| ID | 수준 | 규칙 |
|---|---|---|
| BE-19 | MUST | Entity 클래스는 단수 PascalCase(`Employee`)로 짓고 `@Table(name = "employees")`로 ERD 테이블 이름을 적는다. 테이블은 Flyway로만 만들고 바꾼다(`spring.jpa.hibernate.ddl-auto=none` 유지). Entity를 API 응답으로 그대로 내보내지 않고 응답 DTO로 바꾼다(API 공통 설계 가이드 5장). 이유: JPA가 테이블을 몰래 바꾸면 Flyway 기록과 실제 DB가 달라진다. |
| BE-20 | MUST | 연관관계(`@ManyToOne`, `@OneToOne`)는 `fetch = FetchType.LAZY`로 둔다. 목록 조회에서 연관 데이터가 필요하면 fetch join이나 `@EntityGraph`로 한 번에 가져온다. Entity에 `@Setter`·`@Data`를 붙이지 않고, 값 변경은 뜻이 드러나는 메서드(`closeCase()`)로 한다. 이유: 기본 즉시 로딩과 목록 반복 조회(N+1)는 쿼리를 수십 번 날리고, 아무 데서나 값을 바꾸면 상태 규칙이 깨진다. |
| BE-21 | MUST | `@Transactional`은 서비스 클래스·메서드에 붙인다. 조회만 하는 메서드는 `@Transactional(readOnly = true)`. 컨트롤러에는 붙이지 않는다. 이유: 여러 테이블을 바꾸는 작업이 중간에 실패하면 전부 되돌려야 한다. |

### 로그인과 권한 (Spring Security, JWT, OAuth2)

| ID | 수준 | 규칙 |
|---|---|---|
| BE-22 | MUST | Spring Security 설정(`SecurityFilterChain`)은 `global/config`의 공통 설정 한 곳에만 둔다. 세션은 쓰지 않고(STATELESS), 로그인 없이 열어 둘 주소는 목록으로 적고(`permitAll`) 나머지는 모두 로그인을 요구한다. 역할 검사는 DB 역할 이름(`hasRole("HEALTH_MANAGER")`)으로 한다. 이유: 보안 설정이 여러 곳에 흩어지면 빠진 주소가 생긴다. |
| BE-23 | MUST | 기업·본인 데이터인지는 서비스에서 로그인한 계정 기준으로 확인한다. 요청 body·query로 들어온 `companyId`·`role`·`accountId`를 권한 근거로 쓰지 않는다(API 공통 설계 가이드 7장). 다른 기업 데이터는 404 `RESOURCE_NOT_FOUND`로 답한다. 이유: 화면에서 숨긴 값도 요청을 조작하면 바꿀 수 있다. |
| BE-24 | MUST | JWT는 `Authorization: Bearer {accessToken}` 헤더로 받는다(API 공통 설계 가이드 4장). 서명 키는 환경변수 `JWT_SECRET`으로 읽는다. 토큰 검증은 필터 한 곳에서만 하고, 토큰 원문을 로그·오류 응답에 남기지 않는다(COM-08). 만료 시간, 갱신(Refresh), 폐기, 쿠키 사용 여부는 AUTH 설계를 따른다. 이유: 토큰이 새면 그 사람으로 로그인할 수 있다. |
| BE-25 | MUST | 외부 계정 로그인은 Google만 쓴다(12/18 사용자 확인. 기업용 서비스라 일반 소셜 로그인은 넣지 않는다). OAuth2 절차는 직접 구현하지 않고 Spring Security OAuth2 Client(`spring-boot-starter-oauth2-client`)를 쓴다. 클라이언트 ID·비밀값·리다이렉트 주소는 `.env.example`에 있는 `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `GOOGLE_REDIRECT_URI`로 읽는다. Google 로그인에 성공해도 우리 계정과 역할을 확인한 뒤에 JWT를 발급한다. 세부 흐름은 AUTH 설계를 따른다. 이유: 직접 만든 OAuth 코드는 보안 구멍이 생기기 쉽다. |

### 예약 작업 (Scheduler)

| ID | 수준 | 규칙 |
|---|---|---|
| BE-26 | MUST | `@EnableScheduling`은 설정 클래스 한 곳에만 붙인다. `@Scheduled` 메서드는 실행 시간(cron)을 설정값으로 빼고 `zone = "Asia/Seoul"`을 적는다. 메서드 안에서는 서비스 메서드만 부르고, 같은 작업이 두 번 돌아도 결과가 같게 만든다(이미 보낸 알림은 다시 보내지 않기). 실패는 로그로 남기고 다음 실행을 막지 않는다. 이유: 서버 시간대가 달라도 정해진 시각에 돌아야 하고, 재시작·중복 실행으로 알림이 두 번 가면 안 된다. |

### 실시간 알림 (WebSocket)

| ID | 수준 | 규칙 |
|---|---|---|
| BE-27 | MUST | WebSocket 연결도 로그인한 사용자만 받는다(연결할 때 JWT 확인). 알림은 받는 사람 본인에게만 보낸다. 먼저 `notifications` 테이블에 저장한 뒤 보내고, 메시지에는 알림 ID·제목 정도만 담고 건강 수치·판정 같은 건강정보는 넣지 않는다. 이유: 연결이 끊겨도 알림 목록 API로 다시 볼 수 있어야 하고, 실시간 메시지는 기록·권한 확인이 약하다. |

- 실시간 알림은 STOMP로 보낸다(12/18 확정). 로그인 토큰은 연결할 때 STOMP `CONNECT` 프레임 헤더(`Authorization: Bearer ...`)로 보내고, 서버는 `ChannelInterceptor`에서 검사한다. 토큰을 접속 주소의 쿼리(`?token=`)에 넣지 않는다(주소는 로그에 남는다).
- 공통 알림 API는 COMMON 영역 하나로 둔다: API-COMMON-001(내 알림 목록), API-COMMON-002(읽음 처리), API-COMMON-003(실시간 연결). 경로는 `/api/v1/notifications`, 담당 강문석(HEALTH 명세 COMMON 섹션). 다른 영역 명세에 같은 기능을 만들지 않는다.
- 알림 종류와 예약 규칙은 알림 설계(WBS 6.5.13~15)에서 정한다. 그전까지: 새 알림 종류를 만들기 전에 묻는다.

## AI 서비스 (Python / FastAPI)

| ID | 수준 | 규칙 |
|---|---|---|
| PY-01 | MUST | 클래스는 CapWords: `EmployeeAnalyzer`, `RAGService`. |
| PY-02 | MUST | 함수·변수는 snake_case: `search_guidelines`. |
| PY-03 | MUST | 모듈 파일명은 소문자 + 필요 시 밑줄: `employee_analyzer.py`. |
| PY-04 | MUST | 고정 상수는 UPPER_SNAKE_CASE: `DEFAULT_TOP_K`. |
| PY-07 | SHOULD | import는 표준 → 외부 → 내부 순. ruff가 추가되면 ruff가 정렬한다. |
| PY-08 | MUST | FastAPI 요청 파라미터와 Pydantic 모델 필드에 타입을 선언한다. 응답은 반환 타입 또는 response_model로 정의한다. |
| PY-09 | SHOULD | 그 밖의 주요 함수와 서비스 경계에도 타입 힌트를 쓴다. |

### LLM과 Embedding

| ID | 수준 | 규칙 |
|---|---|---|
| PY-10 | MUST | LLM·Embedding 호출은 한 모듈(호출 전용 클라이언트)에서만 한다. API 키는 환경변수로 읽는다(LLM 제공업체는 OpenAI로 확정, 학원 제공 키. 변수 이름은 `.env.example`의 `OPENAI_API_KEY`. 쓸 모델은 아직 미정). 모델 이름, 온도, 최대 토큰은 설정값으로 빼고 코드 곳곳에 적지 않는다. 호출마다 타임아웃을 정하고, 실패는 숨기지 않고 오류로 올린다(COM-07, Spring Boot는 503 `SERVICE_UNAVAILABLE`로 안내). `async def` 안에서는 비동기 클라이언트를 쓴다. 이유: 모델을 바꿀 때 한 곳만 고치고, 응답이 없을 때 서버 전체가 멈추지 않게 한다. |
| PY-11 | MUST | 외부 LLM·Embedding으로 보내기 전에 개인정보 제거 함수를 반드시 거친다. 무엇을 보내고 무엇을 지울지는 개인정보 보호 설계와 RAG 및 Agent 설계서를 따른다. 프롬프트와 LLM 응답 원문은 로그에 남기지 않는다(COM-08). 이유: 외부 AI 회사로 나간 건강정보는 되돌릴 수 없다. |
| PY-12 | MUST | 문서를 저장할 때와 검색할 때 같은 Embedding 모델·같은 차원을 쓴다. 저장할 때 어떤 모델로 만들었는지 함께 기록한다. 모델을 바꾸면 기존 문서를 전부 다시 임베딩한다. 이유: 다른 모델로 만든 벡터끼리는 비교가 안 된다. |

### RAG와 검색 (RAG, Hybrid Search)

| ID | 수준 | 규칙 |
|---|---|---|
| PY-13 | MUST | RAG 답변은 검색된 문서를 근거로만 만들고 출처(문서 제목·링크)를 함께 돌려준다. 근거 문서가 없으면 지어내지 않고 "확인된 자료가 없다"고 답한다. 외부 원문(국가건강정보포털 등)은 이용 조건에 따라 내용을 바꾸지 않고 출처를 표시한다(외부 API v0.1 문서). 이유: 건강 안내는 틀리면 위험하고, 근거가 보여야 보건 담당자가 검토할 수 있다. |
| PY-14 | SHOULD | Hybrid Search(벡터 검색+키워드 검색) 결합 방식, 가중치, top-k는 RAG 및 Agent 설계서를 따른다(설계 전, 정해지지 않음). 권한·문서 종류로 거르는 조건은 검색 결과를 받은 뒤가 아니라 검색할 때 함께 건다. 이유: 검색한 뒤에 거르면 결과 수가 줄고 권한 밖 문서가 섞일 수 있다. |

### AI Agent

| ID | 수준 | 규칙 |
|---|---|---|
| PY-15 | MUST | Agent가 부를 수 있는 도구(tool)는 허용 목록으로만 정하고, 조회 위주로 만든다. 안내문 발송, 완료 처리처럼 상태를 바꾸는 일은 Agent가 직접 하지 않고 초안만 만든 뒤 보건 담당자가 확인하고 Spring Boot API로 처리한다(API 공통 설계 가이드 8장: AI 초안과 보건 담당자의 검토·발송을 구분). 도구 하나의 입력·출력은 Pydantic 모델로 정한다(PY-08). 이유: AI가 잘못 판단해도 실제 사람에게 바로 나가지 않게 한다. |

- FastAPI가 MySQL 업무 데이터에 직접 연결할지, Spring Boot가 넘겨준 값만 쓸지는 시스템 아키텍처를 따른다. 그전까지: MySQL에 직접 연결하지 않는다.

### PDF 처리

| ID | 수준 | 규칙 |
|---|---|---|
| PY-16 | MUST | PDF는 처리 전에 형식(PDF)과 크기(10MB, 10,485,760바이트 이하)를 먼저 확인한다(API 공통 설계 가이드 7장). 처리 중 만든 임시 파일은 끝나면 지운다. 원본 내용과 추출한 글자는 로그에 남기지 않는다. 글자를 못 뽑으면 빈 결과로 넘기지 않고 실패로 알린다(COM-07). 이유: 빈 결과를 성공처럼 넘기면 검수에서 "정상"으로 보일 수 있다. |

- 사진 결과지의 글자 읽기(OCR)는 PaddleOCR(한국어 mobile 모델)을 쓴다(12/16 사용자 결정, 12/18 시스템 아키텍처 v0.2). OCR은 사진에만 쓰고, 사진은 서버에서 PDF 한 개로 합쳐 저장한다.
- 사진 업로드는 설정값 하나로 켜고 끈다(이름 미정, 예: `PHOTO_UPLOAD_ENABLED`). 로컬은 켜고 배포 서버는 끈다. 꺼져 있으면 프론트는 사진 버튼을 숨기고 백엔드는 사진 파일을 받지 않는다. 이유: OCR은 메모리를 많이 써서 2GB 배포 서버에 올리기 어렵다.
- 전자 PDF에서 글자를 뽑을 라이브러리(pypdf, PyMuPDF 등)는 아직 고르지 않았다. 그전까지: 새 라이브러리를 넣기 전에 묻는다(COM-05).

## Database (MySQL, MongoDB Atlas)

| ID | 수준 | 규칙 |
|---|---|---|
| DB-01 | MUST | 자체 테이블·컬럼은 소문자 snake_case: `follow_up_cases`, `employee_id`. |
| DB-02 | SHOULD | 단일 대리키 이름은 `id`. ERD가 우선. |
| DB-03 | SHOULD | 외래키는 참조 대상·역할 + `_id`: `company_id`. ERD가 우선. |
| DB-04 | SHOULD | 직접 작성 SQL 키워드는 대문자: `SELECT`, `WHERE`. |

- 테이블 이름은 ERD(Flyway V1~V4)에서 복수형으로 정해졌다(`companies`, `employees`, `follow_up_cases`). 새 테이블도 같은 방식으로 짓고, 애매하면 묻는다.
- 기존·외부 스키마는 서식 때문에 바꾸지 않는다.

| ID | 수준 | 규칙 |
|---|---|---|
| DB-05 | MUST | 관계형 DB는 MySQL이다(12/18 사용자 확인). 테이블 변경은 `backend/src/main/resources/db/migration/`에 다음 번호의 새 Flyway 파일(`V5__설명.sql`)로만 한다. 이미 병합된 마이그레이션 파일은 고치지 않는다. 이유: 다른 사람 PC와 서버에 이미 적용된 파일을 고치면 Flyway가 실행을 멈춘다. |

### Vector DB (MongoDB Atlas)

| ID | 수준 | 규칙 |
|---|---|---|
| DB-06 | MUST | Vector DB는 MongoDB Atlas다(12/18 사용자 확인). 접속 주소는 환경변수로 읽고 코드에 적지 않는다(새 키는 `.env.example`에 빈 값으로 추가, COM-08). 벡터 인덱스·검색 인덱스는 손으로만 만들지 않고 만드는 스크립트나 정의 파일을 저장소에 남긴다. 컬렉션·필드·인덱스 이름은 RAG 및 Agent 설계서를 따른다. 이유: 누가 언제 어떤 인덱스를 만들었는지 남아야 다른 사람 환경에서도 똑같이 만들 수 있다. |

- Atlas에 무엇을 저장할지는 RAG 및 Agent 설계서와 개인정보 보호 설계가 정한다. 그전까지: 검색용 문서(지침·건강정보 콘텐츠)만 넣고, 임직원 개인정보와 검진 결과는 넣지 않는다.

## 인프라 (Docker, AWS, GitHub Actions)

| ID | 수준 | 규칙 |
|---|---|---|
| INF-01 | MUST | 서비스 추가, 포트·환경변수 변경은 `compose.yaml`(공통 파일)에서 하고 먼저 묻는다(COM-05). 비밀값은 이미지에 넣지 않는다: `Dockerfile`에서 `.env`를 `COPY`하거나 `ENV`로 비밀값을 적지 않고, 실행할 때 환경변수로 넣는다. 개발용 포트는 지금처럼 `127.0.0.1`에만 연다. 이유: 이미지에 들어간 비밀값은 이미지를 받은 누구나 꺼낼 수 있다. |
| INF-02 | MUST | AWS 접근 키를 코드, 저장소, 이미지, 로그에 넣지 않는다. GitHub Actions에서 AWS에 접근할 때는 GitHub Secrets(가능하면 OIDC 연결)를 쓴다. 이유: 공개된 AWS 키는 몇 분 안에 악용되어 요금이 나온다. |
| INF-03 | MUST | GitHub Actions 워크플로(`.github/workflows/`)는 공통 파일이다. 비밀값은 GitHub Secrets로만 쓰고 `echo` 등으로 출력하지 않는다. 검사를 끄거나 건너뛰게 바꿔서 통과시키지 않는다(COM-07). |

- 배포 구성(12/18 시스템 아키텍처 v0.2): AWS EC2 t3.small 1대(메모리 2GB, 스왑 2GB)에 Docker Compose로 nginx, Spring Boot, FastAPI, MySQL을 함께 띄운다. nginx는 화면 빌드 파일을 주고 API·WebSocket 요청을 Spring Boot로 넘긴다. 주소는 DuckDNS 무료 주소, HTTPS 인증서는 Let's Encrypt. MongoDB Atlas(M0)와 LLM·임베딩 API는 서버 밖 외부 서비스다.
- 빌드는 서버가 아니라 GitHub Actions에서 하고, 서버는 실행만 한다. 이유: 메모리 2GB 서버에서 빌드하면 멈출 수 있다.
- 아직 미정: 빌드 결과를 서버로 옮기는 방식, PDF 원본 저장 위치(서버 안 또는 S3). 그전까지: 배포용 워크플로와 저장소 설정 파일을 만들기 전에 묻는다.

## 외부 공공데이터 API

- 쓸 API와 신청·사용 조건은 노션 "외부 API v0.1" 문서를 따른다. 서비스 키는 환경변수로 읽고 코드·로그에 남기지 않는다(COM-08). 외부 API 호출은 백엔드나 AI 서비스에서 하고, 브라우저에서 직접 부르지 않는다.

## 아직 정하지 않은 것

임의로 정하지 않는다. "그전까지" 방식대로 하고, 없거나 애매하면 사용자에게 묻는다.

- JSON 필드 표기·성공 응답·페이지네이션 → API 공통 설계 가이드(합의 필요). 그전까지: camelCase, 담당 API 명세서를 따른다.
- Atlas 컬렉션·필드·인덱스, RAG 세부값·프롬프트·Agent 도구, Spring ↔ AI 호출 계약 → RAG 및 Agent 설계서. 그전까지: 컬렉션을 새로 만들지 않고, RAG·Agent 코드를 쓰기 전에 묻는다(PY-10~16).
- 토큰 보관·만료·갱신, Google 로그인 세부 흐름 → AUTH 설계(박아란). 그전까지: 토큰 코드를 쓰기 전에 묻는다.
- 알림 종류·예약 규칙 → 알림 설계(WBS 6.5.13~15). 그전까지: 새 알림 종류를 만들기 전에 묻는다.
- FastAPI의 MySQL 직접 연결, 서비스 내부 폴더 구조, Swagger 공개 범위, 빌드 결과 전달 방식, PDF 원본 저장 위치 → 시스템 아키텍처. 그전까지: 직접 연결하지 않고, 기존 구조를 따르고, 배포 환경은 `SWAGGER_ENABLED=false`, 배포 설정 파일은 만들기 전에 묻는다.
- LLM 모델, AI 프레임워크, 전자 PDF 라이브러리, 기술별 버전 → 기술 스택 문서. 그전까지: 넣기 전에 묻는다(COM-05).
- 공통 컴포넌트 추가 → 팀 합의. 그전까지: 각자 화면 폴더 안에서 만들고 `src/components/`는 고치지 않는다.

## 충돌 시

언어·프레임워크 필수 조건과 보안이 가장 우선한다. 그다음 기술별 규칙이 공통 기본값보다 우선한다. 이 파일과 요구사항이 충돌하거나 판단이 애매하면 추측하지 말고 차이를 설명한 뒤 사용자에게 묻는다.

(규칙 77개: MUST 62, SHOULD 15. BE-14는 해당하는 경우에만 지키는 필수 규칙이다. ID 결번 AI-02, COM-03, FE-04/05/07/08, BE-06, PY-05/06은 삭제된 번호이며 누락이 아니다. AI-04는 개발자 검토 의무로 사람용 문서에만 둔다.)
