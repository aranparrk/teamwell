package com.teamwell.backend.global.config;

import com.teamwell.backend.auth.StompAuthInterceptor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * 실시간 알림(API-COMMON-003)에 쓰는 STOMP over WebSocket 설정.
 * 서버 1대 기준이라 메시지를 서버 메모리에서 전달한다. 서버를 여러 대로 늘리면 외부 메시지 브로커가 필요하다.
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    /** 연결 주소. 같은 주소(출처)의 화면에서 온 연결만 받는다(스프링 기본값). */
    static final String ENDPOINT = "/ws";

    // 끊긴 연결을 양쪽이 알아차리도록 10초마다 신호를 주고받는다.
    private static final long[] HEARTBEAT_MILLIS = {10_000, 10_000};

    private final StompAuthInterceptor stompAuthInterceptor;
    private final TaskScheduler messageBrokerTaskScheduler;

    // 스케줄러는 이 설정을 바탕으로 만들어지므로 @Lazy로 순환 참조를 피한다.
    public WebSocketConfig(StompAuthInterceptor stompAuthInterceptor,
            @Lazy @Qualifier("messageBrokerTaskScheduler") TaskScheduler messageBrokerTaskScheduler) {
        this.stompAuthInterceptor = stompAuthInterceptor;
        this.messageBrokerTaskScheduler = messageBrokerTaskScheduler;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint(ENDPOINT);
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/queue")
                .setHeartbeatValue(HEARTBEAT_MILLIS)
                .setTaskScheduler(messageBrokerTaskScheduler);
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(stompAuthInterceptor);
    }
}
