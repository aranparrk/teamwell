import client from "./client";

/**
 * 내 건강 대시보드(API-EMP-001). 보여 줄 것이 없으면 객체는 null, 개수는 0으로 온다.
 * @returns {Promise<{
 *   currentExam: { assignmentId: number, attendanceStatus: string, dueOn: string | null } | null,
 *   followUp: { activeCaseCount: number, checklistTotal: number, checklistCompleted: number },
 *   nextConsultation: { id: number, scheduledAt: string, location: string } | null,
 *   unreadNotificationCount: number,
 * }>}
 * @throws 403 FORBIDDEN(현재 소속 없음)
 */
export async function getMyDashboard() {
  const response = await client.get("/dashboards/me");
  return response.data.data;
}
