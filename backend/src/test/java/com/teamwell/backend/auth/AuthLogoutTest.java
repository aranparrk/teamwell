package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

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
import tools.jackson.databind.ObjectMapper;

/**
 * 로그아웃(API-AUTH-006) 테스트. local 시드 계정(비밀번호 teamwell-local-pass, 모두 가짜 값)으로 로그인한 뒤 로그아웃한다.
 * 앱 전체를 띄우고 Flyway 시드를 쓰므로 MySQL이 필요하다. 클래스 전체 @Transactional로 테스트가 바꾼 데이터를 되돌린다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class AuthLogoutTest {

    private static final String SEED_PASSWORD = "teamwell-local-pass";
    private static final String EMAIL = "employee1@teamwell.test";
    private static final String LOGOUT_PATH = "/api/v1/auth/logout";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private RefreshTokenProvider refreshTokenProvider;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("UT-BE-AUTH-022 쿠키로 로그아웃하면 204와 쿠키 삭제를 주고 세션을 폐기해 그 토큰으로 갱신할 수 없다")
    void logoutWithCookieRevokesSession() {
        Login login = login();

        MvcTestResult result = logout(login.refreshToken(), null, true);

        assertThat(result).hasStatus(HttpStatus.NO_CONTENT);
        assertClearsCookie(result);
        assertThat(isRevoked(login.refreshToken())).isTrue();
        assertThat(mvc.post().uri("/api/v1/auth/token/refresh")
                .cookie(new Cookie(AuthController.REFRESH_COOKIE_NAME, login.refreshToken()))
                .header("X-CSRF-Protection", "1"))
                .hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @DisplayName("UT-BE-AUTH-023 이미 로그아웃했거나 쿠키·토큰이 없어도 204와 쿠키 삭제를 준다")
    void repeatedOrEmptyLogoutSucceeds() {
        Login login = login();
        logout(login.refreshToken(), null, true);

        MvcTestResult again = logout(login.refreshToken(), null, true);
        MvcTestResult empty = logout(null, null, false);

        for (MvcTestResult result : new MvcTestResult[] {again, empty}) {
            assertThat(result).hasStatus(HttpStatus.NO_CONTENT);
            assertClearsCookie(result);
        }
    }

    @Test
    @DisplayName("UT-BE-AUTH-024 쿠키 없이 Access Token만 보내도 그 토큰의 세션(sid)을 폐기한다")
    void logoutWithAccessTokenOnlyRevokesItsSession() {
        Login login = login();

        assertThat(logout(null, login.accessToken(), false)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(isRevoked(login.refreshToken())).isTrue();
    }

    @Test
    @DisplayName("UT-BE-AUTH-025 쿠키와 Access Token이 서로 다른 세션이면 403이고 어느 세션도 폐기하지 않는다")
    void mismatchedCookieAndTokenAreRejected() {
        Login first = login();
        Login second = login();

        assertThat(logout(first.refreshToken(), second.accessToken(), true)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(isRevoked(first.refreshToken())).isFalse();
        assertThat(isRevoked(second.refreshToken())).isFalse();
    }

    @Test
    @DisplayName("UT-BE-AUTH-026 쿠키가 있는데 X-CSRF-Protection 헤더가 없으면 403이고 세션을 폐기하지 않는다")
    void cookieWithoutCsrfHeaderIsRejected() {
        Login login = login();

        assertThat(logout(login.refreshToken(), null, false)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(isRevoked(login.refreshToken())).isFalse();
    }

    private record Login(String accessToken, String refreshToken) {
    }

    private Login login() {
        MvcTestResult result = mvc.post().uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-CSRF-Protection", "1")
                .content(objectMapper.writeValueAsString(new LoginRequest(EMAIL, SEED_PASSWORD)))
                .exchange();
        assertThat(result).hasStatus(HttpStatus.OK);
        String setCookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        String refreshToken = setCookie.substring(setCookie.indexOf('=') + 1, setCookie.indexOf(';'));
        String accessToken = objectMapper.readTree(result.getResponse().getContentAsByteArray())
                .path("data").path("accessToken").asString();
        return new Login(accessToken, refreshToken);
    }

    private MvcTestResult logout(String refreshToken, String accessToken, boolean withCsrfHeader) {
        var request = mvc.post().uri(LOGOUT_PATH);
        if (refreshToken != null) {
            request = request.cookie(new Cookie(AuthController.REFRESH_COOKIE_NAME, refreshToken));
        }
        if (accessToken != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
        }
        if (withCsrfHeader) {
            request = request.header("X-CSRF-Protection", "1");
        }
        return request.exchange();
    }

    private void assertClearsCookie(MvcTestResult result) {
        assertThat(result.getResponse().getHeader(HttpHeaders.SET_COOKIE))
                .startsWith(AuthController.REFRESH_COOKIE_NAME + "=;")
                .contains("Max-Age=0", "Path=/api/v1/auth", "HttpOnly");
    }

    /** JPA가 들고 있는 변경(revoke)을 DB에 보낸 뒤 JdbcTemplate으로 확인한다. */
    private boolean isRevoked(String refreshToken) {
        entityManager.flush();
        return jdbcTemplate.queryForObject(
                "SELECT revoked_at IS NOT NULL FROM auth_sessions WHERE token_hash = ?",
                Boolean.class, refreshTokenProvider.hash(refreshToken));
    }
}
