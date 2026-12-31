# TeamWell

AI 기반 근로자 건강검진 사후관리 업무 지원 서비스입니다.

## 로컬 개발환경 실행

Docker와 Docker Compose가 필요합니다. 처음 클론한 뒤 저장소 루트에서 `.env`를 준비하세요.

```bash
cp .env.example .env
```

`.env`에 `DB_PASSWORD`와 `MYSQL_ROOT_PASSWORD`를 설정한 뒤 네 서비스를 실행합니다.

```bash
docker compose up -d --build
```

| 서비스 | 접속 주소 |
| --- | --- |
| React | [http://127.0.0.1:5173](http://127.0.0.1:5173/) |
| Spring Boot 상태 확인 | [http://127.0.0.1:8080/actuator/health](http://127.0.0.1:8080/actuator/health) |
| FastAPI 상태 확인 | [http://127.0.0.1:8000/health](http://127.0.0.1:8000/health) |
| MySQL | `127.0.0.1:3307`, DB 및 사용자 `teamwell`, 비밀번호 `DB_PASSWORD` |

React를 거쳐 백엔드에 연결되는지는 [프록시 상태 확인](http://127.0.0.1:5173/api/actuator/health)에서 볼 수 있습니다.

코드 변경을 자동 반영하려면 `docker compose up --watch`를 실행합니다. 종료할 때는 `docker compose down`을 실행합니다.

## 인증번호 문자 보내기

평소에는 실제 문자를 보내지 않습니다. `SPRING_PROFILES_ACTIVE=local`이면 인증번호가 백엔드 로그에 `[개발용 문자]`로 나옵니다.

실제 문자로 확인할 때만 `.env`에 아래 세 값을 채우고 백엔드를 다시 켭니다. 하나라도 비어 있으면 실제로 보내지 않습니다.

| 이름 | 값 |
| --- | --- |
| `SOLAPI_API_KEY` | [솔라피](https://solapi.com) 콘솔에서 발급한 API Key |
| `SOLAPI_API_SECRET` | 같이 발급된 API Secret |
| `SOLAPI_SENDER_NUMBER` | 솔라피에 등록한 발신번호 |

- 켜졌는지는 백엔드 로그의 `문자 발송: 솔라피로 실제 발송합니다.`로 확인합니다.
- 솔라피 콘솔의 API Key 허용 IP에 백엔드가 실행되는 곳의 공인 IP가 있어야 합니다.
- 한 건마다 요금이 빠지므로 확인이 끝나면 세 값을 다시 비웁니다.
- 자동 테스트는 `.env`에 값이 있어도 실제 문자를 보내지 않습니다.

## 프론트엔드 개발

[실행 방법 및 코딩 컨벤션](frontend/README.md)과 [공통 컴포넌트 사용 예시](https://app.notion.com/436378382eb381fc9ab9cfb88fd840f7)를 참고하세요.

## Git 협업

- 기능 브랜치는 `feature/*`로 만들고 `develop`에 PR을 올립니다. `main`은 배포용입니다.
- 커밋 메시지는 `type: 작업 내용 #이슈번호` 형식을 사용합니다. 예를 들어 `chore: 공통 개발환경 구성 #1`입니다.
- Git에는 `.env.example`을 공유하고, 실제 값은 각자 `.env`에서 관리합니다.
