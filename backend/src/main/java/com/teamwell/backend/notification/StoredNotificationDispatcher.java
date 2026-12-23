package com.teamwell.backend.notification;

import org.springframework.stereotype.Component;

/**
 * 기본 발송기. 실시간 전송(API-COMMON-003)이 아직 없어서, 알림을 저장하면 직원의 알림 목록에 보이므로 성공으로 본다.
 * 결과지 반려 알림(API-HEALTH-004)과 같은 방식이다.
 * TODO: 실시간 알림 연결이 생기면 실제 전송 결과를 돌려주도록 바꾼다.
 */
@Component
public class StoredNotificationDispatcher implements NotificationDispatcher {

    @Override
    public DispatchResult dispatch(Notification notification) {
        return DispatchResult.sent();
    }
}
