package com.teamwell.backend.notification;

/**
 * 실시간으로 보내는 메시지(API-COMMON-003). 새 알림이 왔다는 사실만 알리고, 내용은 화면이 목록 API로 다시 받는다.
 * 본문에는 건강정보가 있을 수 있어 넣지 않는다(BE-27).
 */
public record NotificationMessage(Long notificationId, NotificationType type, String title) {

    static NotificationMessage of(Notification notification) {
        return new NotificationMessage(notification.getId(), notification.getNotificationType(),
                notification.getTitle());
    }
}
