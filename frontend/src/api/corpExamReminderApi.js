import client from "./client";

/** 미수검 재직자의 검진 독려 알림을 보낸다(API-CORP-018). */
export async function sendCorpExamReminders(assignmentIds) {
  const response = await client.post("/exam-reminders", { assignmentIds });
  return response.data.data;
}

/** 기업 검진 독려 발송 이력을 페이지로 조회한다(API-CORP-019). */
export async function getCorpExamReminderHistory(params = {}) {
  const response = await client.get("/exam-reminders", { params });
  return response.data.data;
}
