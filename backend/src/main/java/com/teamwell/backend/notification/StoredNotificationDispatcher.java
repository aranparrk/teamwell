package com.teamwell.backend.notification;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * 기본 발송기. 알림을 저장하면 직원의 알림 목록에 보이므로 저장된 것을 발송 성공으로 본다.
 * 지금 접속해 있는 직원에게는 저장이 확정된 뒤 실시간으로도 알린다(API-COMMON-003).
 * 접속해 있지 않거나 실시간 전송이 안 돼도 목록에서 볼 수 있으므로 발송 결과는 바뀌지 않는다.
 */
@Component
public class StoredNotificationDispatcher implements NotificationDispatcher {

    private final NotificationRecipientReader recipientReader;
    private final ApplicationEventPublisher eventPublisher;

    public StoredNotificationDispatcher(NotificationRecipientReader recipientReader,
            ApplicationEventPublisher eventPublisher) {
        this.recipientReader = recipientReader;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public DispatchResult dispatch(Notification notification) {
        recipientReader.findAccountId(notification).ifPresent(accountId -> eventPublisher.publishEvent(
                new NotificationSentEvent(accountId, NotificationMessage.of(notification))));
        return DispatchResult.sent();
    }
}
