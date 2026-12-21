import client from "./client";

/**
 * 개발용 토큰 발급(백엔드 local 프로필 전용, POST /api/v1/dev/tokens).
 * 비밀번호 없이 시드 계정으로 들어갈 때 쓴다. 진짜 로그인은 아래 login()이다.
 * @param {string} email 시드 계정 이메일
 * @returns {Promise<{ accessToken: string, accountId: number, role: string }>}
 */
export async function issueDevToken(email) {
  const response = await client.post("/dev/tokens", { email });
  return response.data;
}

/**
 * 일반 로그인(API-AUTH-001, POST /api/v1/auth/login).
 * 성공하면 서버가 Refresh Token을 HttpOnly 쿠키(TW_REFRESH)로 내려준다. 화면에서는 쿠키를 다루지 않는다.
 * @param {{ email: string, password: string }} credentials
 * @returns {Promise<{ accessToken: string, tokenType: string, expiresAt: string, accountId: number, role: string, companyId: number | null, employeeId: number | null }>}
 * @throws 401 INVALID_CREDENTIALS, 403 FORBIDDEN(비활성·소속 없음), 400 VALIDATION_FAILED
 */
export async function login({ email, password }) {
  const response = await client.post(
    "/auth/login",
    { email, password },
    {
      headers: { "X-CSRF-Protection": "1" },
      // 비밀번호가 틀려서 난 401은 토큰 만료가 아니므로 갱신을 시도하지 않는다.
      skipAuthRefresh: true,
    },
  );
  return response.data.data;
}
