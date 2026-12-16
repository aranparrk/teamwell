# TeamWell 프론트엔드

## 로컬 실행

Node.js 24가 필요합니다. `frontend` 디렉터리에서 실행합니다.

```bash
npm ci
npm run dev
```

Vite가 표시한 로컬 주소에서 공통 컴포넌트 미리보기를 열 수 있습니다. 사이드바에서 데이터 표시, 입력, 피드백 예시를 확인합니다. 탐색 영역에서 탭과 페이지네이션을 조작해 볼 수 있습니다.

```bash
npm run lint
npm run build
```

## 프론트엔드 코딩 컨벤션

- 화면을 개발하기 전에 [공통 컴포넌트 사용 예시](https://app.notion.com/436378382eb381fc9ab9cfb88fd840f7)에서 기존 컴포넌트를 확인합니다. 공통 UI는 `src/components`, 화면 골격은 `src/layouts`에 둡니다. 화면별 API 호출, 데이터 처리, 권한 판단과 검증은 해당 화면에서 관리합니다.
- 스타일은 React와 styled-components로 작성합니다. 스타일 전용 props에는 `$variant`처럼 `$` 접두사를 씁니다. 화면 시안의 Tailwind 클래스는 디자인 토큰을 참조하는 스타일로 옮깁니다.
- 색상, 글꼴, 글자 크기, 줄 간격, 간격, 모서리, 그림자, 레이아웃에는 `src/index.css`의 공통 변수(`--color-*`, `--font-*`, `--line-height-*`, `--space-*`, `--radius-*`, `--shadow-*`, `--layout-*`)를 먼저 적용합니다. 공통 규격을 추가하거나 수정할 때는 디자인 가이드와 사용 예시도 함께 갱신합니다.
- 한글 본문은 Noto Sans KR, 통계와 숫자에는 Inter를 사용합니다. 장문은 `--font-size-body-long`과 `--line-height-body-long`을 사용합니다.
- 일반 UI 아이콘에는 Lucide React와 공통 `Icon`을 사용합니다. 같은 기능에는 동일한 아이콘을 사용하고, 아이콘만 있는 버튼에는 `IconButton`의 `label`로 동작 이름을 부여합니다. 브랜드 로고와 파비콘은 기존 이미지 자산을 사용합니다.
- 라이트와 다크에 동일한 시맨틱 변수를 사용합니다. 테마별 값은 `src/index.css`에서 관리하고, 전환 동작은 `ThemeProvider`의 Context를 사용합니다.
- 상태는 텍스트 또는 아이콘을 함께 표시합니다. 레이블, 오류 메시지, 키보드 포커스와 일반 텍스트의 명도 대비(4.5:1 이상)를 확인합니다. 공통 컴포넌트를 변경하면 대표 사용 화면에서 두 테마와 해당 컴포넌트의 입력·비활성·로딩 등 관련 상태를 확인합니다.
