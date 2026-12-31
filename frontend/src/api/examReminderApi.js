import client from "./client";

/**
 * 추가검진 미제출 재안내(API-HEALTH-019, POST /api/v1/exam-assignments/{assignmentId}/reminders).
 * 알림을 만들어 바로 보낸다. 발송에 실패해도 201이고 deliveryStatus가 FAILED다.
 * @param {number} assignmentId 추가검진 ID
 * @returns {Promise<{ notificationId: number, deliveryStatus: "SENT"|"FAILED" }>}
 * @throws 404 RESOURCE_NOT_FOUND, 409 INVALID_STATE(제출 기한 전·이미 제출·관리 중이 아닌 건)
 */
export async function sendExamReminder(assignmentId) {
  const response = await client.post(
    `/exam-assignments/${assignmentId}/reminders`,
  );
  return response.data.data;
}
