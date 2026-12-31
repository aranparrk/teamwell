package com.teamwell.backend.notification;

import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 새 알림을 받는 직원의 열려 있는 화면에 보낸다(API-COMMON-003). 접속해 있지 않으면 아무 일도 일어나지 않는다.
 */
@Slf4j
@Component
public class NotificationPusher {

    /** 화면은 앞에 /user를 붙여 구독한다. 그러면 자기 계정으로 온 메시지만 받는다. */
    private static final String DESTINATION = "/queue/notifications";

    private final SimpMessagingTemplate messagingTemplate;

    public NotificationPusher(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    // 저장이 확정(커밋)된 뒤에만 보낸다. 그 전에 보내면 화면이 목록을 받을 때 알림이 아직 없거나, 저장이 취소될 수 있다.
    @TransactionalEventListener
    public void push(NotificationSentEvent event) {
        try {
            messagingTemplate.convertAndSendToUser(String.valueOf(event.accountId()), DESTINATION, event.message());
        } catch (MessagingException e) {
            // 알림은 이미 저장돼 목록에서 볼 수 있으므로 요청을 실패로 바꾸지 않고 기록만 남긴다(COM-07).
            log.warn("실시간 알림 전송 실패. notificationId={}", event.message().notificationId(), e);
        }
    }
}
