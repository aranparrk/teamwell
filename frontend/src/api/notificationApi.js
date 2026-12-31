import client from "./client";

/**
 * 내 알림 목록(API-COMMON-001). 발송에 성공한 본인 알림만 최신순으로 온다.
 * @param {{ unreadOnly?: boolean, page?: number, size?: number }} params page는 0부터 센다.
 * @returns {Promise<{ items: { notificationId: number, type: string, title: string, body: string, sentAt: string, readAt: string | null, examAssignmentId: number | null, followUpCaseId: number | null }[], page: number, size: number, totalCount: number, totalPages: number }>}
 */
export async function getNotifications(params) {
  const response = await client.get("/notifications", { params });
  return response.data.data;
}

/**
 * 알림 읽음 처리(API-COMMON-002). 처음 읽은 시각만 남고, 다시 불러도 바뀌지 않는다.
 * @param {number | string} notificationId
 * @returns {Promise<{ notificationId: number, readAt: string }>}
 * @throws 404 RESOURCE_NOT_FOUND(없거나 본인 알림이 아님)
 */
export async function markNotificationRead(notificationId) {
  const response = await client.patch(`/notifications/${notificationId}`, {
    read: true,
  });
  return response.data.data;
}
