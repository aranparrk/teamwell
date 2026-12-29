package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.ObjectMapper;

/**
 * Google 로그인과 계정 연결(API-AUTH-002~004) 테스트. 진짜 Google은 부르지 않는다.
 * 요청마다 실제로 저장되어야 해서 @Transactional을 쓰지 않고, 만든 계정을 직접 지운다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class GoogleLoginTest {

    private static final String PASSWORD = "fake-password-only-for-test";
    private static final Map<String, Object> LOGIN = Map.of("purpose", "LOGIN");
    private static final Map<String, Object> LINK = Map.of("purpose", "LINK", "currentPassword", PASSWORD);

    // 틀린 비밀번호 횟수가 이메일별로 서버 메모리에 남는다. 테스트끼리 섞이지 않게 매번 다른 이메일을 쓴다.
    private static int sequence = 0;

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private GoogleOAuthClient googleOAuthClient;

    private GoogleFlowTester google;
    private String email;
    private String googleSubject;

    @BeforeEach
    void setUp() {
        sequence++;
        email = "google-login-%d@teamwell.test".formatted(sequence);
        googleSubject = "fake-google-login-" + sequence;
        deleteAccounts();
        insertAccount(email);
        google = new GoogleFlowTester(mvc, objectMapper, googleOAuthClient);
        google.chooseGoogleAccount(new GoogleIdentity(googleSubject, email, true));
    }

    @AfterEach
    void deleteAccounts() {
        jdbcTemplate.update("""
                DELETE s FROM auth_sessions s JOIN accounts a ON a.id = s.account_id
                WHERE a.email LIKE 'google-login-%'
                """);
        jdbcTemplate.update("DELETE FROM accounts WHERE email LIKE 'google-login-%'");
    }

    @Test
    @DisplayName("UT-BE-AUTH-125 연결된 Google 계정으로 로그인하면 토큰을 받고 갱신도 된다")
    void logsInWithLinkedGoogle() {
        linkDirectly(email, googleSubject);

        MvcTestResult result = google.run(null, LOGIN);

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(google.data(result).path("status").asString()).isEqualTo("AUTHENTICATED");
        assertThat(google.data(result).path("login").path("accessToken").asString()).isNotBlank();
        Cookie refreshCookie = result.getResponse().getCookie(AuthController.REFRESH_COOKIE_NAME);
        assertThat(refreshCookie.isHttpOnly()).isTrue();
        assertThat(mvc.post().uri("/api/v1/auth/token/refresh")
                .header(AuthController.CSRF_HEADER, "1").cookie(refreshCookie)).hasStatus(HttpStatus.OK);
    }

    @Test
    @DisplayName("UT-BE-AUTH-126 연결되지 않은 Google이면 이메일이 같아도 401이고 계정을 만들거나 연결하지 않는다")
    void unlinkedGoogleIsRejected() {
        int accountCount = accountCount();

        assertError(google.run(null, LOGIN), HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");

        assertThat(accountCount()).isEqualTo(accountCount);
        assertThat(savedSubject(email)).isNull();
    }

    @Test
    @DisplayName("UT-BE-AUTH-127 비활성 계정이나 소속이 없는 계정은 Google로도 403이고 세션을 만들지 않는다")
    void unusableAccountIsRejected() {
        linkDirectly(email, googleSubject);
        jdbcTemplate.update("UPDATE accounts SET disabled_at = NOW() WHERE email = ?", email);
        assertError(google.run(null, LOGIN), HttpStatus.FORBIDDEN, "FORBIDDEN");

        jdbcTemplate.update("UPDATE accounts SET disabled_at = NULL, role = 'EMPLOYEE' WHERE email = ?", email);
        assertError(google.run(null, LOGIN), HttpStatus.FORBIDDEN, "FORBIDDEN");
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM auth_sessions s JOIN accounts a ON a.id = s.account_id WHERE a.email = ?
                """, Integer.class, email)).isZero();
    }

    @Test
    @DisplayName("UT-BE-AUTH-128 같은 결과를 두 번 교환하면 두 번째는 401이다")
    void resultIsUsedOnce() {
        linkDirectly(email, googleSubject);
        MvcTestResult callback = google.returnFromGoogle(google.start(null, LOGIN), "code=fake-code");

        assertThat(google.exchange(callback)).hasStatus(HttpStatus.OK);
        assertError(google.exchange(callback), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");
    }

    @Test
    @DisplayName("UT-BE-AUTH-129 시작한 브라우저가 아니거나 state가 다르거나 이미 쓴 콜백이면 결과를 주지 않는다")
    void foreignCallbackIsRejected() {
        linkDirectly(email, googleSubject);
        MvcTestResult started = google.start(null, LOGIN);
        Cookie flowCookie = started.getResponse().getCookie(GoogleLoginController.FLOW_COOKIE_NAME);

        assertNoResult(google.callback(null, "fake-state", "code=fake-code"));
        assertNoResult(google.callback(flowCookie, "other-state", "code=fake-code"));
        verify(googleOAuthClient, never()).authenticate(any(), any(), any());

        MvcTestResult restarted = google.start(null, LOGIN);
        google.returnFromGoogle(restarted, "code=fake-code");
        assertNoResult(google.returnFromGoogle(restarted, "code=fake-code"));
    }

    @Test
    @DisplayName("UT-BE-AUTH-130 Google에서 취소하면 CANCELLED, 검증에 실패하면 FAILED이고 로그인되지 않는다")
    void cancelAndFailureAreReported() {
        linkDirectly(email, googleSubject);
        MvcTestResult cancelled = google.exchange(
                google.returnFromGoogle(google.start(null, LOGIN), "error=access_denied"));
        assertThat(google.data(cancelled).path("status").asString()).isEqualTo("CANCELLED");

        when(googleOAuthClient.authenticate(any(), any(), any()))
                .thenThrow(new OAuth2AuthenticationException("invalid_id_token"));
        MvcTestResult failed = google.run(null, LOGIN);
        assertThat(google.data(failed).path("status").asString()).isEqualTo("FAILED");
        assertThat(failed.getResponse().getCookie(AuthController.REFRESH_COOKIE_NAME)).isNull();
    }

    @Test
    @DisplayName("UT-BE-AUTH-131 로그인한 본인이 현재 비밀번호를 확인하고 연결하면 그 Google로 로그인할 수 있다")
    void linksGoogle() {
        MvcTestResult result = google.run(loginWithPassword(), LINK);

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(google.data(result).path("status").asString()).isEqualTo("LINKED");
        assertThat(savedSubject(email)).isEqualTo(googleSubject);
        assertThat(google.data(google.run(null, LOGIN)).path("status").asString()).isEqualTo("AUTHENTICATED");
    }

    @Test
    @DisplayName("UT-BE-AUTH-132 연결을 시작할 때 로그인하지 않았거나 현재 비밀번호가 없거나 틀리면 거절한다")
    void linkRequiresLoginAndPassword() {
        assertError(google.start(null, LINK), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");

        String accessToken = loginWithPassword();
        assertError(google.start(accessToken, Map.of("purpose", "LINK")),
                HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertError(google.start(accessToken, Map.of("purpose", "LINK", "currentPassword", "fake-wrong-password")),
                HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
    }

    @Test
    @DisplayName("UT-BE-AUTH-133 이미 Google이 연결된 계정이거나 다른 계정에 연결된 Google이면 409이고 바뀌지 않는다")
    void duplicateLinkIsRejected() {
        String otherEmail = "google-login-other@teamwell.test";
        insertAccount(otherEmail);
        linkDirectly(otherEmail, googleSubject);
        String accessToken = loginWithPassword();

        assertError(google.run(accessToken, LINK), HttpStatus.CONFLICT, "DUPLICATE_RESOURCE");
        assertThat(savedSubject(email)).isNull();

        linkDirectly(email, "fake-google-first");
        assertError(google.start(accessToken, LINK), HttpStatus.CONFLICT, "INVALID_STATE");
        assertThat(savedSubject(email)).isEqualTo("fake-google-first");
    }

    @Test
    @DisplayName("UT-BE-AUTH-134 Google에 다녀오는 사이에 로그아웃하면 401이고 연결되지 않는다")
    void linkAfterLogoutIsRejected() {
        String accessToken = loginWithPassword();
        MvcTestResult callback = google.returnFromGoogle(google.start(accessToken, LINK), "code=fake-code");
        assertThat(mvc.post().uri("/api/v1/auth/logout")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)).hasStatus(HttpStatus.NO_CONTENT);

        assertError(google.exchange(callback), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");
        assertThat(savedSubject(email)).isNull();
    }

    @Test
    @DisplayName("UT-BE-AUTH-135 X-CSRF-Protection 헤더가 없으면 시작과 결과 교환 모두 403이다")
    void missingCsrfHeaderIsRejected() {
        assertError(mvc.post().uri("/api/v1/auth/google/authorizations")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(LOGIN)).exchange(), HttpStatus.FORBIDDEN, "FORBIDDEN");
        assertError(mvc.post().uri("/api/v1/auth/google/exchange").exchange(), HttpStatus.FORBIDDEN, "FORBIDDEN");
    }

    @Test
    @DisplayName("UT-BE-AUTH-136 같은 IP에서 10분 안에 50번 넘게 시작하면 429다")
    void tooManyStartsAreRejected() {
        for (int i = 0; i < 50; i++) {
            assertThat(startFrom("192.0.2.60")).hasStatus(HttpStatus.OK);
        }

        assertError(startFrom("192.0.2.60"), HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED");
        assertThat(startFrom("192.0.2.61")).hasStatus(HttpStatus.OK);
    }

    private MvcTestResult startFrom(String ip) {
        return mvc.post().uri("/api/v1/auth/google/authorizations")
                .with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                })
                .header(AuthController.CSRF_HEADER, "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(LOGIN))
                .exchange();
    }

    private void assertNoResult(MvcTestResult callback) {
        assertThat(callback.getResponse().getCookie(GoogleLoginController.RESULT_COOKIE_NAME).getValue()).isEmpty();
        assertError(google.exchange(callback), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");
    }

    private void assertError(MvcTestResult result, HttpStatus status, String code) {
        assertThat(result).hasStatus(status).bodyJson().extractingPath("$.error.code").isEqualTo(code);
    }

    private String loginWithPassword() {
        MvcTestResult result = mvc.post().uri("/api/v1/auth/login")
                .header(AuthController.CSRF_HEADER, "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest(email, PASSWORD)))
                .exchange();
        assertThat(result).hasStatus(HttpStatus.OK);
        return google.data(result).path("accessToken").asString();
    }

    private void insertAccount(String accountEmail) {
        jdbcTemplate.update("INSERT INTO accounts (email, password_hash, role) VALUES (?, ?, 'OPERATOR')",
                accountEmail, passwordEncoder.encode(PASSWORD));
    }

    private void linkDirectly(String accountEmail, String subject) {
        jdbcTemplate.update("UPDATE accounts SET google_subject = ? WHERE email = ?", subject, accountEmail);
    }

    private String savedSubject(String accountEmail) {
        return jdbcTemplate.queryForObject(
                "SELECT google_subject FROM accounts WHERE email = ?", String.class, accountEmail);
    }

    private int accountCount() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM accounts", Integer.class);
    }
}
