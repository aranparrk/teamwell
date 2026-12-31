import client from "./client";

/**
 * 내가 받은 사후관리 안내 목록(API-EMP-011). 최신순이고, 발송에 성공한 안내만 온다.
 * @param {{ keyword?: string, page?: number, size?: number, sort?: string }} [params] page는 0부터
 * @returns {Promise<{ items: object[], page: number, size: number, totalCount: number, totalPages: number }>}
 */
export async function getMyFollowUpGuidances(params) {
  const response = await client.get("/employees/me/follow-up-guidances", {
    params,
  });
  return response.data.data;
}

/**
 * 안내 본문과 실천 체크리스트(API-EMP-012). 읽음 처리는 하지 않는다.
 * @param {number | string} notificationId
 * @returns {Promise<{ notificationId: number, caseId: number, caseStatus: string, title: string, body: string, sentAt: string, checklistItems: object[] }>}
 * @throws 404 RESOURCE_NOT_FOUND(없거나 다른 사람의 안내)
 */
export async function getMyFollowUpGuidance(notificationId) {
  const response = await client.get(
    `/employees/me/follow-up-guidances/${notificationId}`,
  );
  return response.data.data;
}

/**
 * 실천 항목 완료·해제(API-EMP-013). 같은 값을 다시 보내도 결과가 같다.
 * @param {number} itemId
 * @param {boolean} completed
 * @returns {Promise<{ itemId: number, completedAt: string | null }>}
 * @throws 404 RESOURCE_NOT_FOUND, 409 INVALID_STATE(끝난 사후관리)
 */
export async function updateChecklistItem(itemId, completed) {
  const response = await client.patch(
    `/employees/me/checklist-items/${itemId}`,
    { completed },
  );
  return response.data.data;
}
