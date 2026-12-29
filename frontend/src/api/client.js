import axios from "axios";
import {
  clearAccessToken,
  getAccessToken,
  setAccessToken,
} from "./accessToken";
import { getErrorCode } from "./errorMessage";

/** 토큰 갱신 주소(API-AUTH-005). 이 요청이 401이면 다시 갱신하지 않는다. */
export const REFRESH_PATH = "/auth/token/refresh";

/**
 * 서버 호출은 이 인스턴스 하나로만 한다(FE-13).
 * baseURL이 /api/v1이라 각 API 함수는 "/employees"처럼 뒷부분만 쓴다.
 * withCredentials는 갱신·로그아웃 때 HttpOnly 쿠키(TW_REFRESH)를 함께 보내려고 켠다.
 */
const client = axios.create({
  baseURL: "/api/v1",
  withCredentials: true,
});

// 갱신 성공·실패를 로그인 상태(AuthProvider)에 알리는 함수. AuthProvider가 등록한다.
let onRefreshed = () => {};
let onAuthFailure = () => {};

/**
 * AuthProvider가 로그인 상태를 바꿀 수 있게 연결한다.
 * @param {{ onRefreshed?: (loginData: object) => void, onAuthFailure?: () => void }} handlers
 */
export function setAuthHandlers(handlers) {
  onRefreshed = handlers.onRefreshed ?? (() => {});
  onAuthFailure = handlers.onAuthFailure ?? (() => {});
}

// 여러 요청이 동시에 401을 받아도 갱신 요청은 한 번만 보낸다(AUTH 명세 005: 중복 refresh 합치기).
let refreshPromise = null;

/**
 * 쿠키로 Access Token을 새로 받는다(API-AUTH-005).
 * @returns {Promise<object>} 로그인 정보(accessToken, accountId, role, companyId, employeeId)
 * @throws 쿠키가 없거나 세션이 끝났으면 401 오류를 그대로 던진다.
 */
export function refreshAccessToken() {
  if (!refreshPromise) {
    refreshPromise = client
      .post(REFRESH_PATH, null, {
        headers: { "X-CSRF-Protection": "1" },
        skipAuthRefresh: true,
      })
      .then((response) => {
        const loginData = response.data.data;
        setAccessToken(loginData.accessToken);
        onRefreshed(loginData);
        return loginData;
      })
      .finally(() => {
        refreshPromise = null;
      });
  }
  return refreshPromise;
}

// 요청마다 메모리의 토큰을 Authorization 헤더에 붙인다.
client.interceptors.request.use((config) => {
  const token = getAccessToken();
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

// 401이면 한 번만 갱신하고 원래 요청을 다시 보낸다. 갱신도 실패하면 로그아웃 상태로 바꾼다.
client.interceptors.response.use(
  (response) => response,
  async (error) => {
    const { config, response } = error;
    // 비밀번호가 틀려서 난 401은 토큰 만료가 아니다. 갱신하고 다시 보내면 틀린 횟수만 두 번 세어진다.
    const isUnauthorized =
      response?.status === 401 && getErrorCode(error) !== "INVALID_CREDENTIALS";
    if (
      !isUnauthorized ||
      !config ||
      config.skipAuthRefresh ||
      config.retried
    ) {
      throw error;
    }

    try {
      await refreshAccessToken();
    } catch {
      // 갱신 실패는 "다시 로그인해야 함"으로 처리한다. 원래 요청의 401을 그대로 올려 화면도 실패를 알게 한다.
      clearAccessToken();
      onAuthFailure();
      throw error;
    }

    config.retried = true;
    return client(config);
  },
);

export default client;
