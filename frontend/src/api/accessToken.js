// 로그인 토큰(Access Token)은 메모리에만 둔다(AUTH 명세 1.1: React 메모리 저장).
// localStorage·sessionStorage에 넣지 않는다. 새로고침하면 사라지고, 그때는 쿠키(TW_REFRESH)로 다시 받는다.
let accessToken = null;

export function getAccessToken() {
  return accessToken;
}

export function setAccessToken(token) {
  accessToken = token;
}

export function clearAccessToken() {
  accessToken = null;
}
