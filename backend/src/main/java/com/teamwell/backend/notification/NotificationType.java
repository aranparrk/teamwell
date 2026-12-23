package com.teamwell.backend.notification;

/**
 * 알림 종류(notifications.notification_type). 이 작업에서는 결과지 반려 알림만 만든다.
 */
public enum NotificationType {
    EXAM_SCHEDULE,
    EXAM_REMINDER,
    EXAM_REJECTED,
    FOLLOW_UP_GUIDANCE,
    CONSULTATION_SCHEDULE
}
