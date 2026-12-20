# TeamWell 프론트엔드

## 로컬 실행

Node.js 24가 필요합니다. `frontend` 디렉터리에서 실행합니다.

```bash
npm ci
npm run dev
```

Vite가 표시한 로컬 주소의 `/preview`에서 공통 컴포넌트 미리보기를 열 수 있습니다. 사이드바에서 데이터 표시, 입력, 피드백 예시를 확인합니다. 탐색 영역에서 탭과 페이지네이션을 조작해 볼 수 있습니다.

```bash
npm run lint
npm run build
```

## 로그인·화면 이동·서버 호출

첫 화면(`/`)은 로그인 상태에 따라 `/login` 또는 역할별 첫 화면으로 이동합니다.

- **개발용 로그인**: 지금 `/login`은 시드 계정을 골라 개발용 토큰으로 로그인하는 화면입니다. 백엔드를 local 프로필로 켜야 동작합니다(`backend/README.md`). 진짜 로그인 화면은 #55에서 바꿉니다. 토큰은 메모리에만 있어서 새로고침하면 다시 로그인해야 합니다.
- **역할별 첫 화면**: 운영자 `/ops`, 인사 담당자 `/corp`, 보건 담당자 `/health`, 임직원 `/me`. 인사·보건 담당자는 사이드바의 "내 건강으로 전환"으로 `/me`에 갈 수 있습니다.
- **화면 추가**: 라우트는 `src/routes/AppRoutes.jsx` 한 곳에서 관리합니다. 메뉴는 `src/routes/menus.js`에 있고, 각 메뉴는 지금 빈 화면(`PlaceholderPage`)입니다. 내 화면을 만들면 `AppRoutes.jsx`의 그 자리를 바꾸고 하위 화면(상세 등)을 추가합니다. 헤더·사이드바는 `AppShell`이 그리므로 화면에서 다시 넣지 않습니다.
- **화면 제목·경로**: 제목은 피그마 화면 이름을 씁니다(`menus.js`의 `title`). 화면 위 경로("기업명 / 화면 제목")는 `PageHeader`에 `usePageBreadcrumbs(title)` 값을 넘겨 만들고, 기업명을 직접 적지 않습니다. 예시는 `src/pages/PlaceholderPage.jsx`입니다.
- **하위 메뉴**: 피그마에서 펼치는 메뉴(▾)는 `menus.js`의 그 메뉴에 `children: [{ label, path }]`를 달면 됩니다. 하위 메뉴가 있는 메뉴는 펼침 버튼이 되므로 자기 `path`는 지웁니다. 라우트는 하위 메뉴 주소로 자동으로 생깁니다. 공통 `Sidebar`는 고치지 않습니다.
- **로그인 정보**: `useAuth()`로 `account.accountId`, `account.role`을 읽습니다. 화면을 숨기는 것은 편의이고 실제 권한 검사는 서버가 합니다.
- **서버 호출**: `src/api/client.js`의 공통 인스턴스만 씁니다. `axios.create`나 `fetch`를 새로 만들지 않습니다. 기능별 API 함수를 `src/api/`에 만들고(예: `employeeApi.js`의 `getEmployees`), 주소는 `/api/v1` 뒤만 씁니다(`client.get("/employees")`). 토큰은 자동으로 붙고, 401이면 토큰 갱신 후 한 번 다시 보냅니다.
- **오류 표시**: `src/api/errorMessage.js`의 `getErrorMessage(error)`로 서버가 준 한국어 문구를, `getErrorCode(error)`로 오류 코드를, `getFieldErrors(error)`로 칸별 오류를 꺼냅니다. `error.message`는 화면에 보여 주지 않습니다.

## 프론트엔드 코딩 컨벤션

- 화면을 개발하기 전에 [공통 컴포넌트 사용 예시](https://app.notion.com/436378382eb381fc9ab9cfb88fd840f7)에서 기존 컴포넌트를 확인합니다. 공통 UI는 `src/components`, 화면 골격은 `src/layouts`에 둡니다. 화면별 API 호출, 데이터 처리, 권한 판단과 검증은 해당 화면에서 관리합니다.
- 스타일은 React와 styled-components로 작성합니다. 스타일 전용 props에는 `$variant`처럼 `$` 접두사를 씁니다. 화면 시안의 Tailwind 클래스는 디자인 토큰을 참조하는 스타일로 옮깁니다.
- 색상, 글꼴, 글자 크기, 줄 간격, 간격, 모서리, 그림자, 레이아웃에는 `src/index.css`의 공통 변수(`--color-*`, `--font-*`, `--line-height-*`, `--space-*`, `--radius-*`, `--shadow-*`, `--layout-*`)를 먼저 적용합니다. 공통 규격을 추가하거나 수정할 때는 디자인 가이드와 사용 예시도 함께 갱신합니다.
- 한글 본문은 Noto Sans KR, 통계와 숫자에는 Inter를 사용합니다. 장문은 `--font-size-body-long`과 `--line-height-body-long`을 사용합니다.
- 일반 UI 아이콘에는 Lucide React와 공통 `Icon`을 사용합니다. 같은 기능에는 동일한 아이콘을 사용하고, 아이콘만 있는 버튼에는 `IconButton`의 `label`로 동작 이름을 부여합니다. 브랜드 로고와 파비콘은 기존 이미지 자산을 사용합니다.
- 라이트와 다크에 동일한 시맨틱 변수를 사용합니다. 테마별 값은 `src/index.css`에서 관리하고, 전환 동작은 `ThemeProvider`의 Context를 사용합니다.
- 상태는 텍스트 또는 아이콘을 함께 표시합니다. 레이블, 오류 메시지, 키보드 포커스와 일반 텍스트의 명도 대비(4.5:1 이상)를 확인합니다. 공통 컴포넌트를 변경하면 대표 사용 화면에서 두 테마와 해당 컴포넌트의 입력·비활성·로딩 등 관련 상태를 확인합니다.
