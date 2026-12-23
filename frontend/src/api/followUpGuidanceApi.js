import client from "./client";
import { withoutEmpty } from "./followUpApi";

/**
 * 안내 발송 이력 목록(API-HEALTH-017, GET /api/v1/follow-up-guidances). 목록을 열어도 열람 기록은 남지 않는다.
 * 기간(from·to, 한국 날짜 YYYY-MM-DD)을 비우면 서버가 최근 30일로 본다.
 * 발송에 실패한 안내도 목록에 나오고, counts의 건수와 확인율(readRate, 0~1)은 발송에 성공한 건만 센다.
 * @param {{ from?: string, to?: string, readStatus?: "READ"|"UNREAD", unreadOver7Days?: boolean, deliveryStatus?: "SENT"|"FAILED", keyword?: string, page?: number, size?: number }} params
 * @returns {Promise<{ counts: { sent: number, read: number, unread: number, readRate: number|null }, items: object[], page: number, size: number, totalCount: number, totalPages: number }>}
 * @throws 400 VALIDATION_FAILED(날짜 형식·시작일이 종료일보다 늦음), 403 FORBIDDEN(보건 담당자가 아님)
 */
export async function getFollowUpGuidances(params) {
  const response = await client.get("/follow-up-guidances", {
    params: withoutEmpty(params),
  });
  return response.data.data;
}

/**
 * 안내 발송 상세(API-HEALTH-018, GET /api/v1/follow-up-guidances/{notificationId}).
 * 서버가 열람 기록(VIEW_RESULT)을 남긴 뒤에만 내용을 준다. 기록이 실패하면 500이라 내용도 받지 못한다.
 * 보건 담당자가 열어도 직원의 "확인 완료"(readAt)는 바뀌지 않는다.
 * @param {number} notificationId
 * @returns {Promise<{ notificationId: number, caseId: number, caseStatus: string, employeeName: string, title: string, body: string, createdByName: string|null, deliveries: { deliveryStatus: string, failureReason: string|null, attemptedAt: string }[], readAt: string|null }>}
 * @throws 404 RESOURCE_NOT_FOUND, 500 INTERNAL_ERROR
 */
export async function getFollowUpGuidance(notificationId) {
  const response = await client.get(`/follow-up-guidances/${notificationId}`);
  return response.data.data;
}

/**
 * 발송 실패 알림 다시 보내기(API-HEALTH-016, POST /api/v1/notifications/{notificationId}/deliveries).
 * 새 알림을 만들지 않고 같은 알림을 다시 보내며 시도마다 기록이 쌓인다. 다시 보내도 실패하면 201이고 deliveryStatus가 FAILED다.
 * 안내 전(PENDING) 건의 처음 안내일 때는 needsAdditionalExam이 필수다.
 * @param {number} notificationId
 * @param {{ needsAdditionalExam?: boolean }} [body]
 * @returns {Promise<{ deliveryStatus: string, caseStatus: string|null, additionalExam: { assignmentId: number, roundNo: number, dueOn: string }|null }>}
 * @throws 400 VALIDATION_FAILED, 404 RESOURCE_NOT_FOUND, 409 INVALID_STATE(이미 성공한 알림·완료·취소된 건)
 */
export async function retryNotificationDelivery(notificationId, body) {
  const response = await client.post(
    `/notifications/${notificationId}/deliveries`,
    body,
  );
  return response.data.data;
}
