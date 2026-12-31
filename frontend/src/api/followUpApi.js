import client from "./client";

// 비어 있는 조건은 보내지 않는다(서버가 "조건 없음"으로 본다).
export function withoutEmpty(params) {
  return Object.fromEntries(
    Object.entries(params).filter(
      ([, value]) => value !== undefined && value !== null && value !== "",
    ),
  );
}

/**
 * 사후관리 후보 목록(API-HEALTH-006, GET /api/v1/follow-up-candidates).
 * 승인된 최신 정기검진 결과지 중 질환의심·유질환자 판정이 있고 아직 대상이 아닌 직원이다. 질환의심이 먼저 온다.
 * @param {{ examYear?: number, page?: number, size?: number }} params
 * @returns {Promise<{ items: object[], page: number, size: number, totalCount: number, totalPages: number }>}
 * @throws 400 VALIDATION_FAILED, 403 FORBIDDEN(보건 담당자가 아님)
 */
export async function getFollowUpCandidates(params) {
  const response = await client.get("/follow-up-candidates", {
    params: withoutEmpty(params),
  });
  return response.data.data;
}

/**
 * 사후관리 대상 지정(API-HEALTH-007, POST /api/v1/follow-up-cases).
 * 담당자(assignedToAccountId)를 비우면 지정한 사람이 맡는다.
 * @param {{ submissionId: number, designationReason: string, assignedToAccountId?: number }} body 사유는 필수, 최대 500자
 * @returns {Promise<{ caseId: number, status: string, designatedAt: string }>}
 * @throws 400 VALIDATION_FAILED, 403 FORBIDDEN(다른 보건 담당자가 있는데 본인 결과지), 404 RESOURCE_NOT_FOUND,
 *   409 DUPLICATE_RESOURCE(이미 대상), 409 INVALID_STATE(승인·최신·정기검진 결과지가 아님)
 */
export async function createFollowUpCase(body) {
  const response = await client.post("/follow-up-cases", body);
  return response.data.data;
}

/**
 * 사후관리 대상 목록(API-HEALTH-008, GET /api/v1/follow-up-cases).
 * 목록을 열어도 열람 기록은 남지 않는다. counts는 조건과 상관없이 그 검진 연도의 상태별 건수다.
 * @param {{ status?: string, judgment?: string, examYear?: number, keyword?: string, page?: number, size?: number }} params
 * @returns {Promise<{ counts: { pending: number, inProgress: number, completed: number }, items: object[], page: number, size: number, totalCount: number, totalPages: number }>}
 * @throws 400 VALIDATION_FAILED, 403 FORBIDDEN
 */
export async function getFollowUpCases(params) {
  const response = await client.get("/follow-up-cases", {
    params: withoutEmpty(params),
  });
  return response.data.data;
}

/**
 * 사후관리 대상 상세(API-HEALTH-009, GET /api/v1/follow-up-cases/{caseId}).
 * 서버가 열람 기록(VIEW_RESULT)을 남긴 뒤에만 내용을 준다. 기록이 실패하면 500이라 내용도 받지 못한다.
 * @param {number} caseId
 * @returns {Promise<object>} 직원, 판정, 검사 항목, 초안, 안내, 추가검진, 상담, 체크리스트 등
 * @throws 404 RESOURCE_NOT_FOUND(없거나 다른 기업·퇴사 직원의 건), 500 INTERNAL_ERROR
 */
export async function getFollowUpCase(caseId) {
  const response = await client.get(`/follow-up-cases/${caseId}`);
  return response.data.data;
}

/**
 * 사후관리 관리 완료·지정 취소(API-HEALTH-010, PATCH /api/v1/follow-up-cases/{caseId}).
 * 관리 중인 건은 COMPLETED로 닫고, 안내 전인 건은 CANCELED로 지정을 취소한다. 되돌릴 수 없다.
 * @param {number} caseId
 * @param {{ status: "COMPLETED" | "CANCELED", closureNote?: string }} body 메모는 선택, 최대 500자
 * @returns {Promise<{ caseId: number, status: string, closureReason: string|null, completedAt: string|null, canceledAt: string|null }>}
 * @throws 400 VALIDATION_FAILED, 404 RESOURCE_NOT_FOUND(없거나 다른 기업·퇴사 직원의 건),
 *   409 INVALID_STATE(관리 중이 아닌데 완료, 안내 전이 아닌데 취소, 이미 닫힌 건)
 */
export async function closeFollowUpCase(caseId, body) {
  const response = await client.patch(`/follow-up-cases/${caseId}`, body);
  return response.data.data;
}
