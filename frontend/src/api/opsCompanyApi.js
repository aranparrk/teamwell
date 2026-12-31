import client from "./client";

/**
 * 기업 목록 조회(API-OPS-007). 최근 등록순이다.
 * inviteStatus는 status가 INVITE_REQUIRED일 때만 서버가 적용한다.
 * @param {{ keyword?: string, status?: string, inviteStatus?: string, page?: number, size?: number }} params
 * @returns {Promise<{ items: object[], page: number, size: number, totalCount: number, totalPages: number }>}
 */
export async function getCompanies(params) {
  const response = await client.get("/ops/companies", { params });
  return response.data.data;
}

/**
 * 기업 상세 조회(API-OPS-008). 가입을 완료한 기업은 invitationStatus가 null이다.
 * @returns {Promise<{ companyId: number, companyName: string, businessNumber: string, companyCode: string | null, firstAdmin: { name: string, email: string, employeeNo: string } | null, invitationStatus: string | null, signupStatus: string, createdAt: string }>}
 * @throws 404 RESOURCE_NOT_FOUND
 */
export async function getCompany(companyId) {
  const response = await client.get(`/ops/companies/${companyId}`);
  return response.data.data;
}

/**
 * 기업 정보 수정(API-OPS-009). 바꿀 항목만 보낸다. 초대 이메일을 바꾸면 기존 링크가 취소되고 메일은 보내지 않는다.
 * @param {{ companyName?: string, businessNumber?: string, firstAdminName?: string, firstAdminEmail?: string, firstAdminEmployeeNo?: string }} changes
 * @throws 409 INVALID_STATE(가입 완료 후 기업명 말고 다른 항목 수정), 409 DUPLICATE_RESOURCE(사업자등록번호 중복), 400 VALIDATION_FAILED
 */
export async function updateCompany(companyId, changes) {
  const response = await client.patch(`/ops/companies/${companyId}`, changes);
  return response.data.data;
}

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
