package com.teamwell.backend.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import com.teamwell.backend.account.AccountRole;
import com.teamwell.backend.auth.AuthService;
import com.teamwell.backend.auth.JwtTokenProvider;
import com.teamwell.backend.auth.LoginRequest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 실시간 알림 연결(API-COMMON-003) 테스트. 서버를 실제로 띄우고 WebSocket으로 접속한다. MySQL이 필요하다.
 * 커밋된 뒤에만 전송되므로 롤백에 기대지 않는다. 이 테스트가 만든 알림에는 표시(MARKER)를 달아 그 행만 지우고,
 * 로그인 세션은 끝날 때 폐기한다. 모든 값은 명백한 가짜다(COM-08).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("local")
class RealtimeNotificationTest {

    private static final String MARKER = "실시간 알림 테스트(가짜)";
    private static final String MY_NOTIFICATIONS = "/user/queue/notifications";
    private static final String EMPLOYEE1_EMAIL = "employee1@teamwell.test";
    private static final String EMPLOYEE2_EMAIL = "employee2@teamwell.test";
    private static final String SEED_PASSWORD = "teamwell-local-pass";
    private static final int WAIT_SECONDS = 5;

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AuthService authService;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private NotificationDispatcher dispatcher;

    @Autowired
    private TransactionTemplate transaction;

    @Value("${teamwell.jwt.secret}")
    private String jwtSecret;

    private WebSocketStompClient client;
    private String employee1Token;
    private String employee2Token;
    private long employee1Assignment;

    @BeforeEach
    void setUp() {
        cleanUp();
        client = new WebSocketStompClient(new StandardWebSocketClient());
        employee1Token = login(EMPLOYEE1_EMAIL);
        employee2Token = login(EMPLOYEE2_EMAIL);
        employee1Assignment = jdbc.queryForObject("""
                SELECT a.id FROM exam_assignments a JOIN employees e ON e.id = a.employee_id
                WHERE e.work_email = ? AND a.exam_type = 'REGULAR'
                """, Long.class, EMPLOYEE1_EMAIL);
    }

    @AfterEach
    void tearDown() {
        client.stop();
        logout(employee1Token);
        logout(employee2Token);
        cleanUp();
    }

    @Test
    @DisplayName("UT-BE-COMMON-034 알림이 저장되면 받는 직원의 화면에만 ID·종류·제목을 보내고 본문은 보내지 않는다")
    void pushesOnlyToRecipient() throws Exception {
        BlockingQueue<String> employee1Messages = subscribe(employee1Token);
        BlockingQueue<String> employee2Messages = subscribe(employee2Token);

        long notificationId = transaction.execute(status -> dispatchToEmployee1());

        String received = employee1Messages.poll(WAIT_SECONDS, TimeUnit.SECONDS);
        assertThat(received).isNotNull().doesNotContain("본문");
        JsonNode message = objectMapper.readTree(received);
        assertThat(message.propertyNames()).containsExactlyInAnyOrder("notificationId", "type", "title");
        assertThat(message.path("notificationId").asLong()).isEqualTo(notificationId);
        assertThat(message.path("type").asString()).isEqualTo("EXAM_REJECTED");
        assertThat(message.path("title").asString()).isEqualTo(MARKER);
        assertThat(employee2Messages.poll(500, TimeUnit.MILLISECONDS)).isNull();
    }

    @Test
    @DisplayName("UT-BE-COMMON-035 알림 저장이 취소되면 실시간으로 보내지 않는다")
    void doesNotPushRolledBack() throws Exception {
        BlockingQueue<String> messages = subscribe(employee1Token);

        transaction.executeWithoutResult(status -> {
            dispatchToEmployee1();
            status.setRollbackOnly();
        });

        assertThat(messages.poll(1, TimeUnit.SECONDS)).isNull();
    }

    @Test
    @DisplayName("UT-BE-COMMON-036 토큰이 없거나 틀리거나 로그아웃한 세션이면 연결을 거절한다")
    void rejectsUnauthenticatedConnection() {
        String loggedOutToken = login(EMPLOYEE1_EMAIL);
        logout(loggedOutToken);

        for (String authorization : new String[] {null, "Bearer wrong", "Bearer " + loggedOutToken}) {
            assertThatThrownBy(() -> connect(authorization, new Disconnection())).isNotNull();
        }
    }

    @Test
    @DisplayName("UT-BE-COMMON-037 본인 알림이 아닌 주소를 구독하거나 메시지를 보내면 연결을 끊는다")
    void allowsOnlyOwnNotifications() throws Exception {
        Disconnection afterSubscribe = new Disconnection();
        connect("Bearer " + employee2Token, afterSubscribe)
                .subscribe("/queue/notifications", new Collector(new LinkedBlockingQueue<>()));
        assertThat(afterSubscribe.happened()).isTrue();

        Disconnection afterSend = new Disconnection();
        connect("Bearer " + employee2Token, afterSend).send(MY_NOTIFICATIONS, "{}".getBytes(StandardCharsets.UTF_8));
        assertThat(afterSend.happened()).isTrue();
    }

    @Test
    @DisplayName("UT-BE-COMMON-038 연결할 때 쓴 Access Token이 만료되면 연결을 끊는다")
    void closesWhenTokenExpires() throws Exception {
        var claims = jwtTokenProvider.parse(employee1Token);
        String shortToken = new JwtTokenProvider(jwtSecret, claims.getIssuer(),
                claims.getAudience().iterator().next(), Duration.ofSeconds(3))
                .createAccessToken(Long.valueOf(claims.getSubject()),
                        claims.get(JwtTokenProvider.SESSION_ID_CLAIM, Long.class), AccountRole.EMPLOYEE);
        Disconnection disconnection = new Disconnection();

        StompSession session = connect("Bearer " + shortToken, disconnection);

        assertThat(session.isConnected()).isTrue();
        assertThat(disconnection.happened()).isTrue();
    }

    // ---- 도우미 ----

    private long dispatchToEmployee1() {
        Notification notification = notificationRepository.save(
                Notification.examRejected(employee1Assignment, null, MARKER, "본문(가짜)"));
        dispatcher.dispatch(notification);
        return notification.getId();
    }

    private BlockingQueue<String> subscribe(String token) throws Exception {
        BlockingQueue<String> messages = new LinkedBlockingQueue<>();
        connect("Bearer " + token, new Disconnection()).subscribe(MY_NOTIFICATIONS, new Collector(messages));
        // 구독 요청에는 응답이 없어서 서버가 등록할 시간을 준다.
        Thread.sleep(300);
        return messages;
    }

    private StompSession connect(String authorization, Disconnection disconnection) throws Exception {
        StompHeaders headers = new StompHeaders();
        if (authorization != null) {
            headers.add(HttpHeaders.AUTHORIZATION, authorization);
        }
        return client.connectAsync("ws://localhost:" + port + "/ws", new WebSocketHttpHeaders(), headers,
                disconnection).get(WAIT_SECONDS, TimeUnit.SECONDS);
    }

    private String login(String email) {
        return authService.login(new LoginRequest(email, SEED_PASSWORD)).response().accessToken();
    }

    private void logout(String accessToken) {
        var claims = jwtTokenProvider.parse(accessToken);
        jdbc.update("UPDATE auth_sessions SET revoked_at = NOW() WHERE id = ? AND revoked_at IS NULL",
                claims.get(JwtTokenProvider.SESSION_ID_CLAIM, Long.class));
    }

    private void cleanUp() {
        jdbc.update("DELETE FROM notifications WHERE title = ?", MARKER);
    }

    /** 받은 메시지를 글자 그대로 모은다. */
    private record Collector(BlockingQueue<String> messages) implements StompFrameHandler {

        @Override
        public Type getPayloadType(StompHeaders headers) {
            return byte[].class;
        }

        @Override
        public void handleFrame(StompHeaders headers, Object payload) {
            messages.add(new String((byte[]) payload, StandardCharsets.UTF_8));
        }
    }

    /** 서버가 연결을 끊었는지 기다렸다가 알려 준다. */
    private static class Disconnection extends StompSessionHandlerAdapter {

        private final CompletableFuture<Void> closed = new CompletableFuture<>();

        @Override
        public void handleTransportError(StompSession session, Throwable exception) {
            closed.complete(null);
        }

        boolean happened() throws Exception {
            return closed.thenApply(ignored -> true).completeOnTimeout(false, WAIT_SECONDS, TimeUnit.SECONDS).get();
        }
    }
}
