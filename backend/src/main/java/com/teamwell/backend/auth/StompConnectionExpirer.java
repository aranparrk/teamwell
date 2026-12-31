package com.teamwell.backend.auth;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;

/**
 * Access Token이 만료되면 그 토큰으로 연 실시간 연결을 끊는다(API-COMMON-003).
 * 화면은 토큰을 갱신해 다시 연결한다. 로그아웃·권한 변경·퇴사로 세션이 폐기됐으면 갱신이 안 되므로 다시 연결할 수 없다.
 * 그래서 폐기된 세션의 연결도 일반 요청과 똑같이 길어야 토큰 만료 시간까지만 남는다.
 */
@Component
public class StompConnectionExpirer {

    private final TaskScheduler taskScheduler;
    private final MessageChannel clientOutboundChannel;

    public StompConnectionExpirer(@Qualifier("messageBrokerTaskScheduler") TaskScheduler taskScheduler,
            @Qualifier("clientOutboundChannel") MessageChannel clientOutboundChannel) {
        this.taskScheduler = taskScheduler;
        this.clientOutboundChannel = clientOutboundChannel;
    }

    @EventListener
    public void scheduleClose(SessionConnectedEvent event) {
        if (event.getUser() instanceof StompAccount account) {
            String connectionId = StompHeaderAccessor.wrap(event.getMessage()).getSessionId();
            taskScheduler.schedule(() -> close(connectionId), account.tokenExpiresAt());
        }
    }

    // ERROR를 보내면 스프링이 그 연결을 닫는다. 이미 끊긴 연결이면 아무 일도 일어나지 않는다.
    private void close(String connectionId) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.ERROR);
        accessor.setSessionId(connectionId);
        accessor.setMessage("로그인이 만료되었습니다.");
        clientOutboundChannel.send(MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders()));
    }
}
