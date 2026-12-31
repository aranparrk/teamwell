package com.teamwell.backend.notification;

/**
 * 알림 발송이 성공으로 기록될 것임을 알리는 서버 안의 신호. 실제 전송은 저장이 확정된 뒤 {@link NotificationPusher}가 한다.
 *
 * @param accountId 받는 직원의 계정 ID
 */
public record NotificationSentEvent(Long accountId, NotificationMessage message) {
}
