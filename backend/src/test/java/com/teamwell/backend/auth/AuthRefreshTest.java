package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import io.jsonwebtoken.Claims;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Access Token 갱신(API-AUTH-005) 테스트. local 시드 계정(비밀번호 teamwell-local-pass, 모두 가짜 값)으로 로그인한 뒤 갱신한다.
 * 앱 전체를 띄우고 Flyway 시드를 쓰므로 MySQL이 필요하다. 클래스 전체 @Transactional로 테스트가 바꾼 데이터를 되돌린다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class AuthRefreshTest {

    private static final String SEED_PASSWORD = "teamwell-local-pass";
    private static final String EMAIL = "employee1@teamwell.test";
    private static final String REFRESH_PATH = "/api/v1/auth/token/refresh";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private RefreshTokenProvider refreshTokenProvider;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("UT-BE-AUTH-016 유효한 Refresh Token이면 새 Access Token과 새 쿠키를 주고, 같은 세션 행의 해시만 바뀌며 만료 시각은 그대로다")
    void refreshRotatesTokenInSameSession() {
        String oldToken = loginAndGetRefreshToken();
        long sessionId = sessionIdOf(oldToken);
        LocalDateTime expiresAtBefore = expiresAtOf(sessionId);
        int sessionCountBefore = sessionCount();

        MvcTestResult result = refresh(oldToken, true);

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
        String newToken = cookieValue(result);
        assertThat(newToken).isNotEqualTo(oldToken);

        syncWithDb();
        // 새 행을 만들지 않고 같은 행(sid)의 해시만 새 토큰으로 바뀐다. 만료 시각(로그인 후 8시간)은 그대로다.
        assertThat(sessionCount()).isEqualTo(sessionCountBefore);
        assertThat(sessionIdOf(newToken)).isEqualTo(sessionId);
        assertThat(expiresAtOf(sessionId)).isEqualTo(expiresAtBefore);

        // 새 Access Token에도 같은 세션 번호(sid)가 들어 있다.
        JsonNode data = readJson(result).path("data");
        Claims claims = jwtTokenProvider.parse(data.path("accessToken").asString());
        assertThat(claims.get(JwtTokenProvider.SESSION_ID_CLAIM, Long.class)).isEqualTo(sessionId);
        assertThat(data.path("role").asString()).isEqualTo("EMPLOYEE");
    }

    @Test
    @DisplayName("UT-BE-AUTH-017 회전 뒤 이전 Refresh Token으로 다시 갱신하면 401이고, 새 토큰은 계속 쓸 수 있다")
    void oldTokenIsRejectedAfterRotation() {
        String oldToken = loginAndGetRefreshToken();
        String newToken = cookieValue(refresh(oldToken, true));

        assertThat(refresh(oldToken, true))
                .hasStatus(HttpStatus.UNAUTHORIZED)
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"error": {"code": "AUTH_REQUIRED"}}
                        """);
        assertThat(refresh(newToken, true)).hasStatus(HttpStatus.OK);
    }

    @Test
    @DisplayName("UT-BE-AUTH-018 쿠키가 없거나 없는 토큰이면 401 AUTH_REQUIRED이고 쿠키를 주지 않는다")
    void missingOrUnknownTokenIsRejected() {
        MvcTestResult noCookie = mvc.post().uri(REFRESH_PATH)
                .header("X-CSRF-Protection", "1")
                .exchange();
        MvcTestResult unknown = refresh("fake-unknown-refresh-token", true);

        for (MvcTestResult result : new MvcTestResult[] {noCookie, unknown}) {
            assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED).bodyJson().isLenientlyEqualTo("""
                    {"error": {"code": "AUTH_REQUIRED"}}
                    """);
            assertThat(result.getResponse().getHeader(HttpHeaders.SET_COOKIE)).isNull();
        }
    }

    @Test
    @DisplayName("UT-BE-AUTH-019 폐기되었거나 만료된 세션의 토큰이면 401 AUTH_REQUIRED다")
    void revokedOrExpiredSessionIsRejected() {
        String revokedToken = loginAndGetRefreshToken();
        jdbcTemplate.update("UPDATE auth_sessions SET revoked_at = NOW() WHERE id = ?", sessionIdOf(revokedToken));

        String expiredToken = loginAndGetRefreshToken();
        jdbcTemplate.update("UPDATE auth_sessions SET expires_at = NOW() - INTERVAL 1 MINUTE WHERE id = ?",
                sessionIdOf(expiredToken));
        syncWithDb();

        assertThat(refresh(revokedToken, true)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(refresh(expiredToken, true)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @DisplayName("UT-BE-AUTH-020 로그인 뒤 퇴사로 소속이 끝나면 갱신은 403이고 토큰을 바꾸지 않는다")
    void endedEmployeeCannotRefresh() {
        String token = loginAndGetRefreshToken();
        jdbcTemplate.update("UPDATE employees SET ended_at = NOW() WHERE work_email = ?", EMAIL);
        syncWithDb();

        MvcTestResult result = refresh(token, true);

        assertThat(result).hasStatus(HttpStatus.FORBIDDEN).bodyJson().isLenientlyEqualTo("""
                {"error": {"code": "FORBIDDEN"}}
                """);
        assertThat(result.getResponse().getHeader(HttpHeaders.SET_COOKIE)).isNull();
    }

    @Test
    @DisplayName("UT-BE-AUTH-021 X-CSRF-Protection 헤더가 없으면 403이고 토큰을 바꾸지 않는다")
    void missingCsrfHeaderIsRejected() {
        String token = loginAndGetRefreshToken();

        assertThat(refresh(token, false)).hasStatus(HttpStatus.FORBIDDEN);
        // 거절된 요청은 해시를 바꾸지 않았으므로 같은 토큰으로 정상 갱신된다.
        assertThat(refresh(token, true)).hasStatus(HttpStatus.OK);
    }

    private String loginAndGetRefreshToken() {
        MvcTestResult result = mvc.post().uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-CSRF-Protection", "1")
                .content(objectMapper.writeValueAsString(new LoginRequest(EMAIL, SEED_PASSWORD)))
                .exchange();
        assertThat(result).hasStatus(HttpStatus.OK);
        return cookieValue(result);
    }

    private MvcTestResult refresh(String refreshToken, boolean withCsrfHeader) {
        var request = mvc.post().uri(REFRESH_PATH)
                .cookie(new Cookie(AuthController.REFRESH_COOKIE_NAME, refreshToken));
        if (withCsrfHeader) {
            request = request.header("X-CSRF-Protection", "1");
        }
        return request.exchange();
    }

    private String cookieValue(MvcTestResult result) {
        String setCookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).startsWith(AuthController.REFRESH_COOKIE_NAME + "=");
        return setCookie.substring(setCookie.indexOf('=') + 1, setCookie.indexOf(';'));
    }

    /**
     * JPA가 들고 있는 변경을 DB에 보내고(flush) 기억을 비운다(clear).
     * 테스트 전체가 한 트랜잭션이라, 이걸 안 하면 JdbcTemplate으로 바꾼 값을 JPA가 모르고 옛 값을 쓴다.
     */
    private void syncWithDb() {
        entityManager.flush();
        entityManager.clear();
    }

    private long sessionIdOf(String refreshToken) {
        return jdbcTemplate.queryForObject("SELECT id FROM auth_sessions WHERE token_hash = ?",
                Long.class, refreshTokenProvider.hash(refreshToken));
    }

    private LocalDateTime expiresAtOf(long sessionId) {
        return jdbcTemplate.queryForObject("SELECT expires_at FROM auth_sessions WHERE id = ?",
                LocalDateTime.class, sessionId);
    }

    private int sessionCount() {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM auth_sessions s JOIN accounts a ON a.id = s.account_id WHERE a.email = ?",
                Integer.class, EMAIL);
    }

    private JsonNode readJson(MvcTestResult result) {
        return objectMapper.readTree(result.getResponse().getContentAsByteArray());
    }
}
