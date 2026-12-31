package com.teamwell.backend.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

/**
 * 기본 발송기 테스트. 저장된 알림을 SENT로 돌려주는지만 본다.
 */
class StoredNotificationDispatcherTest {

    @Test
    @DisplayName("UT-BE-HEALTH-130 기본 발송기는 저장된 알림을 SENT로 돌려주고 실패 사유는 없다")
    void returnsSent() {
        Notification notification = Notification.followUpGuidance(1L, 1L, 1L, "제목(가짜)", "본문(가짜)");

        NotificationRecipientReader recipientReader = mock(NotificationRecipientReader.class);
        when(recipientReader.findAccountId(notification)).thenReturn(Optional.empty());

        DispatchResult result = new StoredNotificationDispatcher(recipientReader,
                mock(ApplicationEventPublisher.class)).dispatch(notification);

        assertThat(result.status()).isEqualTo(DeliveryStatus.SENT);
        assertThat(result.failureReason()).isNull();
    }
}
