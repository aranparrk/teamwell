import client from "./client";

/** 미수검 재직자의 검진 독려 알림을 보낸다(API-CORP-018). */
export async function sendCorpExamReminders(request) {
  const response = await client.post("/exam-notifications", request);
  return response.data.data;
}

/** 기업 검진 독려 발송 이력을 페이지로 조회한다(API-CORP-019). */
export async function getCorpExamReminderHistory(params = {}) {
  const response = await client.get("/exam-notifications/history", { params });
  return response.data.data;
}

/** 가장 최근 발송이 실패한 정기검진 독려를 다시 보낸다(API-CORP-020). */
export async function retryCorpExamReminder(notificationId) {
  const response = await client.post(
    `/exam-notifications/${notificationId}/deliveries`,
  );
  return response.data.data;
}
