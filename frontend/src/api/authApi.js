import client from "./client";

/**
 * 개발용 토큰 발급(백엔드 local 프로필 전용, POST /api/v1/dev/tokens).
 * 진짜 로그인(API-AUTH-001)이 생기기 전까지 쓴다.
 * @param {string} email 시드 계정 이메일
 * @returns {Promise<{ accessToken: string, accountId: number, role: string }>}
 */
export async function issueDevToken(email) {
  const response = await client.post("/dev/tokens", { email });
  return response.data;
}
