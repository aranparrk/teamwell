import client from "./client";

/**
 * 기업 등록 사전 검증(API-OPS-005).
 * @returns {Promise<{ valid: boolean, businessNumberAvailable: boolean, message: string }>}
 * @throws 409 DUPLICATE_RESOURCE(이미 등록된 사업자등록번호), 400 VALIDATION_FAILED
 */
export async function validateCompany(body) {
  const response = await client.post("/ops/companies/validation", body);
  return response.data.data;
}

/**
 * 기업 등록 및 최초 담당자 초대(API-OPS-006). 메일 발송에 실패해도 기업은 등록된다(invitationStatus가 FAILED).
 * @returns {Promise<{ companyId: number, companyName: string, invitationStatus: string, signupStatus: string, companyCode: string | null }>}
 */
export async function registerCompany(body) {
  const response = await client.post("/ops/companies", body);
  return response.data.data;
}

/**
 * 가입 초대 메일 다시 보내기(API-OPS-004). 이전 링크는 쓸 수 없게 된다.
 * @throws 409 INVALID_STATE(가입 완료), 429 RATE_LIMITED(3분 대기·24시간 차단), 503 SERVICE_UNAVAILABLE(발송 실패)
 */
export async function resendInvitation(companyId) {
  const response = await client.post(`/ops/companies/${companyId}/invitation`);
  return response.data.data;
}
