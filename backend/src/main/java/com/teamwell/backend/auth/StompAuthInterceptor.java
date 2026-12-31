package com.teamwell.backend.auth;

import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.global.error.BusinessException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

/**
 * 실시간 연결(WebSocket)로 들어오는 메시지를 검사한다(API-COMMON-003, BE-27).
 * <ul>
 *   <li>CONNECT: Authorization 헤더의 토큰과 로그인 세션을 확인한다.</li>
 *   <li>SUBSCRIBE: 본인 알림 주소만 허용한다.</li>
 *   <li>SEND: 화면이 서버로 보내는 메시지는 쓰지 않으므로 막는다.</li>
 * </ul>
 * 여기서 예외를 던지면 서버가 오류를 알리고 연결을 끊는다.
 */
@Component
public class StompAuthInterceptor implements ChannelInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final String MY_NOTIFICATIONS = "/user/queue/notifications";

    private final JwtTokenProvider jwtTokenProvider;
    private final AuthService authService;

    public StompAuthInterceptor(JwtTokenProvider jwtTokenProvider, AuthService authService) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.authService = authService;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        // 하트비트(연결이 살아 있는지 확인하는 신호)에는 명령이 없다.
        StompCommand command = accessor == null ? null : accessor.getCommand();
        if (command == StompCommand.CONNECT || command == StompCommand.STOMP) {
            accessor.setUser(authenticate(message, accessor.getFirstNativeHeader(HttpHeaders.AUTHORIZATION)));
        } else if (command == StompCommand.SUBSCRIBE && !MY_NOTIFICATIONS.equals(accessor.getDestination())) {
            throw new MessageDeliveryException(message, "허용되지 않은 구독 주소입니다.");
        } else if (command == StompCommand.SEND) {
            throw new MessageDeliveryException(message, "메시지를 보낼 수 없습니다.");
        }
        return message;
    }

    private StompAccount authenticate(Message<?> message, String header) {
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            throw new MessageDeliveryException(message, "로그인이 필요합니다.");
        }
        try {
            Claims claims = jwtTokenProvider.parse(header.substring(BEARER_PREFIX.length()));
            AuthenticatedAccount account = new AuthenticatedAccount(Long.valueOf(claims.getSubject()),
                    claims.get(JwtTokenProvider.SESSION_ID_CLAIM, Long.class),
                    AccountRole.valueOf(claims.get(JwtTokenProvider.ROLE_CLAIM, String.class)));
            // 연결은 오래 열려 있으므로 토큰만 믿지 않고 로그아웃·비활성·퇴사도 DB에서 확인한다.
            authService.me(account);
            return new StompAccount(account.accountId(), claims.getExpiration().toInstant());
        } catch (JwtException | IllegalArgumentException | NullPointerException | BusinessException e) {
            // 토큰 원문이 예외나 로그에 남지 않도록 이유를 구분하지 않고 새 예외로 바꾼다(BE-24, COM-08).
            throw new MessageDeliveryException(message, "로그인이 필요합니다.");
        }
    }
}
