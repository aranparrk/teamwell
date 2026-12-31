import client from "./client";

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
