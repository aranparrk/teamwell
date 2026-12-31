import client from "./client";
import { withoutEmpty } from "./followUpApi";

/**
 * AI 안내 초안 만들기(API-HEALTH-011, POST /api/v1/follow-up-cases/{caseId}/drafts).
 * AI가 답할 때까지 최대 60초 걸릴 수 있어서, 부르는 쪽은 기다리는 동안 버튼을 막아야 한다.
 * @param {number} caseId 사후관리 건 번호
 * @returns {Promise<{ draftId: number, aiSummary: string|null, generatedBody: string, sourceReferences: object[]|null, createdAt: string }>}
 * @throws 404 RESOURCE_NOT_FOUND, 409 INVALID_STATE(완료·취소된 건), 503 SERVICE_UNAVAILABLE(AI 오류·시간 초과·미연결)
 */
export async function createFollowUpDraft(caseId) {
  const response = await client.post(`/follow-up-cases/${caseId}/drafts`);
  return response.data.data;
}

/**
 * 직접 작성 안내문 만들기(POST /api/v1/follow-up-cases/{caseId}/manual-drafts). AI를 부르지 않는다.
 * 안 보낸 직접 작성 안내문이 있으면 새로 만들지 않고 그 번호를 준다.
 * @param {number} caseId 사후관리 건 번호
 * @returns {Promise<{ draftId: number }>}
 * @throws 403 FORBIDDEN, 404 RESOURCE_NOT_FOUND, 409 INVALID_STATE(완료·취소된 건, 판정 없음)
 */
export async function createManualFollowUpDraft(caseId) {
  const response = await client.post(
    `/follow-up-cases/${caseId}/manual-drafts`,
  );
  return response.data.data;
}

/**
 * 안내 초안 목록(API-HEALTH-012, GET /api/v1/follow-up-drafts). 목록을 열어도 열람 기록은 남지 않는다.
 * unsent가 true면 발송에 성공한 적 없는 초안 중 안내 전·관리 중 건의 것만 준다.
 * @param {{ unsent?: boolean, caseId?: number, page?: number, size?: number }} params
 * @returns {Promise<{ items: object[], page: number, size: number, totalCount: number, totalPages: number }>}
 * @throws 400 VALIDATION_FAILED, 403 FORBIDDEN
 */
export async function getFollowUpDrafts(params) {
  const response = await client.get("/follow-up-drafts", {
    params: withoutEmpty(params),
  });
  return response.data.data;
}

/**
 * 안내 초안 상세(API-HEALTH-013, GET /api/v1/follow-up-drafts/{draftId}).
 * 서버가 열람 기록(VIEW_RESULT)을 남긴 뒤에만 내용을 준다. 기록이 실패하면 500이라 내용도 받지 못한다.
 * @param {number} draftId
 * @returns {Promise<object>} 직원, 판정, 종합 소견, AI 요약·원본, 수정본, 참고 근거, 검토 정보, 발송 여부
 * @throws 404 RESOURCE_NOT_FOUND, 500 INTERNAL_ERROR
 */
export async function getFollowUpDraft(draftId) {
  const response = await client.get(`/follow-up-drafts/${draftId}`);
  return response.data.data;
}

/**
 * 안내 초안 저장·검토 완료(API-HEALTH-014, PATCH /api/v1/follow-up-drafts/{draftId}).
 * 보낸 칸만 바꾼다. 안 보낸 칸(undefined)은 요청에 담지 않고, null은 그대로 보낸다
 * (editedBody가 null이면 서버가 수정본을 지우고 AI 원본을 쓴다).
 * @param {number} draftId
 * @param {{ editedBody?: string|null, reviewCompleted?: boolean }} changes
 * @returns {Promise<{ draftId: number, editedBody: string|null, reviewedAt: string|null }>}
 * @throws 400 VALIDATION_FAILED, 404 RESOURCE_NOT_FOUND, 409 INVALID_STATE(이미 발송했거나 완료·취소된 건)
 */
export async function updateFollowUpDraft(draftId, changes) {
  const body = Object.fromEntries(
    Object.entries(changes).filter(([, value]) => value !== undefined),
  );
  const response = await client.patch(`/follow-up-drafts/${draftId}`, body);
  return response.data.data;
}

/**
 * 사후관리 안내 발송·재안내(API-HEALTH-015, POST /api/v1/follow-up-cases/{caseId}/guidances).
 * 발송에 실패해도 201이고 deliveryStatus가 FAILED다. 안내 전 건의 첫 발송에서는 needsAdditionalExam이 필수다.
 * @param {number} caseId
 * @param {{ draftId: number, title: string, needsAdditionalExam?: boolean }} body
 * @returns {Promise<{ notificationId: number, deliveryStatus: string, caseStatus: string, additionalExam: { assignmentId: number, roundNo: number, dueOn: string }|null }>}
 * @throws 400 VALIDATION_FAILED, 404 RESOURCE_NOT_FOUND, 409 INVALID_STATE(검토 완료 전·다른 건의 초안·완료·취소된 건)
 */
export async function sendFollowUpGuidance(caseId, body) {
  const response = await client.post(
    `/follow-up-cases/${caseId}/guidances`,
    body,
  );
  return response.data.data;
}
