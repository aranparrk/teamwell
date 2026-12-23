package com.teamwell.backend.followupdraft;

import com.teamwell.backend.notification.DispatchResult;
import com.teamwell.backend.notification.Notification;
import com.teamwell.backend.notification.NotificationDispatcher;

/**
 * 테스트용 가짜 발송기. 발송에 성공하거나 실패하게 고를 수 있다.
 */
public class FakeNotificationDispatcher implements NotificationDispatcher {

    public boolean fail;
    public int calls;

    public void reset() {
        fail = false;
        calls = 0;
    }

    @Override
    public DispatchResult dispatch(Notification notification) {
        calls++;
        return fail ? DispatchResult.failed("발송 실패(테스트)") : DispatchResult.sent();
    }
}
