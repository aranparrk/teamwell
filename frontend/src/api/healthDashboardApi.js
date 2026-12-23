import client from "./client";

/**
 * 보건관리 대시보드(API-HEALTH-005, GET /api/v1/dashboards/health).
 * 검진 연도의 검수·사후관리 숫자와 최근 발송 안내를 준다. 퇴사한 직원은 서버가 숫자에서 뺀다.
 * @param {number} [examYear] 비우면 서버가 올해로 본다.
 * @returns {Promise<{ assignmentCount: number, notSubmittedCount: number, pendingReviewCount: number, needsCheckCount: number, followUp: { pending: number, inProgress: number, completed: number }, completionRate: number | null, unsentDraftCount: number, unreadOver7DaysCount: number, recentGuidances: object[] }>}
 * @throws 400 VALIDATION_FAILED, 403 FORBIDDEN(보건 담당자가 아님)
 */
export async function getHealthDashboard(examYear) {
  const response = await client.get("/dashboards/health", {
    params: examYear ? { examYear } : {},
  });
  return response.data.data;
}
