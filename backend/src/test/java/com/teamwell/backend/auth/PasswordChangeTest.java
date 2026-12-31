package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.ObjectMapper;

/**
 * 로그인 상태 비밀번호 변경(API-AUTH-020) 테스트. 가짜 운영자 계정으로 실제 로그인한 뒤 바꾼다.
 * 요청마다 실제로 저장되어야 다른 세션이 끊기는 것을 볼 수 있어 @Transactional을 쓰지 않고, 만든 계정을 직접 지운다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class PasswordChangeTest {

    private static final String CURRENT_PASSWORD = "fake-current-password-for-test";
    private static final String NEW_PASSWORD = "fake-new-password-for-test";
    private static final String WRONG_PASSWORD = "fake-wrong-password-for-test";

    // 틀린 횟수는 이메일별로 서버 메모리에 남는다. 테스트끼리 섞이지 않게 매번 다른 이메일을 쓴다.
    private static int sequence = 0;

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String email;

    @BeforeEach
    void insertAccount() {
        sequence++;
        email = "password-change-%d@teamwell.test".formatted(sequence);
        deleteAccount();   // 지난 실행이 중간에 멈춰 남은 계정이 있으면 지운다
        jdbcTemplate.update("INSERT INTO accounts (email, password_hash, role) VALUES (?, ?, 'OPERATOR')",
                email, passwordEncoder.encode(CURRENT_PASSWORD));
    }

    @AfterEach
    void deleteAccount() {
        jdbcTemplate.update("""
                DELETE s FROM auth_sessions s JOIN accounts a ON a.id = s.account_id WHERE a.email = ?
                """, email);
        jdbcTemplate.update("""
                DELETE v FROM auth_verifications v JOIN accounts a ON a.id = v.account_id WHERE a.email = ?
                """, email);
        jdbcTemplate.update("DELETE FROM accounts WHERE email = ?", email);
    }

    @Test
    @DisplayName("UT-BE-AUTH-110 현재 비밀번호가 맞으면 204이고 새 비밀번호로만 로그인된다")
    void changesPassword() {
        String accessToken = accessToken(login(CURRENT_PASSWORD));

        assertThat(change(accessToken, CURRENT_PASSWORD, NEW_PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(login(NEW_PASSWORD)).hasStatus(HttpStatus.OK);
        assertThat(login(CURRENT_PASSWORD)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @DisplayName("UT-BE-AUTH-111 바꾸면 지금 로그인은 유지되고 다른 기기의 로그인은 갱신이 401이다")
    void keepsOnlyCurrentSession() {
        MvcTestResult otherDevice = login(CURRENT_PASSWORD);
        MvcTestResult currentDevice = login(CURRENT_PASSWORD);

        assertThat(change(accessToken(currentDevice), CURRENT_PASSWORD, NEW_PASSWORD))
                .hasStatus(HttpStatus.NO_CONTENT);

        assertThat(refresh(otherDevice)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(refresh(currentDevice)).hasStatus(HttpStatus.OK);
    }

    @Test
    @DisplayName("UT-BE-AUTH-112 바꾸면 전에 받아 둔 비밀번호 재설정 인증은 폐기된다")
    void revokesPendingPasswordReset() {
        String accessToken = accessToken(login(CURRENT_PASSWORD));
        jdbcTemplate.update("""
                INSERT INTO auth_verifications (account_id, purpose, destination, token_hash, otp_hmac, expires_at)
                SELECT id, 'PASSWORD_RESET_EMAIL', '01000009999', UNHEX(SHA2(email, 256)), UNHEX(SHA2('fake', 256)),
                       UTC_TIMESTAMP() + INTERVAL 5 MINUTE
                FROM accounts WHERE email = ?
                """, email);

        assertThat(change(accessToken, CURRENT_PASSWORD, NEW_PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM auth_verifications v JOIN accounts a ON a.id = v.account_id
                WHERE a.email = ? AND v.revoked_at IS NULL
                """, Integer.class, email)).isZero();
    }

    @Test
    @DisplayName("UT-BE-AUTH-113 현재 비밀번호가 틀리면 401 INVALID_CREDENTIALS이고 비밀번호와 다른 로그인은 그대로다")
    void wrongCurrentPasswordChangesNothing() {
        MvcTestResult otherDevice = login(CURRENT_PASSWORD);
        String accessToken = accessToken(login(CURRENT_PASSWORD));

        assertThat(change(accessToken, WRONG_PASSWORD, NEW_PASSWORD))
                .hasStatus(HttpStatus.UNAUTHORIZED).bodyJson().isLenientlyEqualTo("""
                        {"error": {"code": "INVALID_CREDENTIALS", "message": "현재 비밀번호를 확인해 주세요. (1/5)"}}
                        """);

        assertThat(refresh(otherDevice)).hasStatus(HttpStatus.OK);
        assertThat(login(CURRENT_PASSWORD)).hasStatus(HttpStatus.OK);
    }

    @Test
    @DisplayName("UT-BE-AUTH-114 현재 비밀번호를 5번째 틀리면 429이고 그 뒤에는 맞는 비밀번호도 막으며 로그인도 함께 잠긴다")
    void tooManyFailuresLocks() {
        String accessToken = accessToken(login(CURRENT_PASSWORD));
        for (int i = 0; i < 4; i++) {
            assertThat(change(accessToken, WRONG_PASSWORD, NEW_PASSWORD)).hasStatus(HttpStatus.UNAUTHORIZED);
        }

        for (String password : new String[] {WRONG_PASSWORD, CURRENT_PASSWORD}) {
            assertThat(change(accessToken, password, NEW_PASSWORD))
                    .hasStatus(HttpStatus.TOO_MANY_REQUESTS).bodyJson().isLenientlyEqualTo("""
                            {"error": {"code": "RATE_LIMITED",
                                       "message": "%s"}}
                            """.formatted("비밀번호를 5번 틀려 10분 동안 다시 시도할 수 없습니다. "
                                    + "비밀번호를 잊었다면 비밀번호 재설정을 이용해 주세요."));
        }
        assertThat(login(CURRENT_PASSWORD)).hasStatus(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    @DisplayName("UT-BE-AUTH-115 새 비밀번호가 15자보다 짧거나 확인 값이 다르거나 현재와 같으면 400이다")
    void invalidNewPasswordIsRejected() {
        String accessToken = accessToken(login(CURRENT_PASSWORD));

        assertValidationFailed(change(accessToken, CURRENT_PASSWORD, "a".repeat(14)));
        assertValidationFailed(change(accessToken,
                new PasswordChangeRequest(CURRENT_PASSWORD, NEW_PASSWORD, NEW_PASSWORD + "x")));
        assertValidationFailed(change(accessToken, CURRENT_PASSWORD, CURRENT_PASSWORD));

        assertThat(login(CURRENT_PASSWORD)).hasStatus(HttpStatus.OK);
    }

    @Test
    @DisplayName("UT-BE-AUTH-116 비밀번호가 없는 Google 전용 계정이면 409 INVALID_STATE다")
    void googleOnlyAccountIsRejected() {
        String accessToken = accessToken(login(CURRENT_PASSWORD));
        jdbcTemplate.update("UPDATE accounts SET password_hash = NULL, google_subject = ? WHERE email = ?",
                "fake-google-" + email, email);

        assertThat(change(accessToken, CURRENT_PASSWORD, NEW_PASSWORD))
                .hasStatus(HttpStatus.CONFLICT).bodyJson().isLenientlyEqualTo("""
                        {"error": {"code": "INVALID_STATE"}}
                        """);
    }

    @Test
    @DisplayName("UT-BE-AUTH-117 토큰이 없거나 이미 로그아웃한 세션이면 401 AUTH_REQUIRED이고 비밀번호는 그대로다")
    void requiresActiveSession() {
        String accessToken = accessToken(login(CURRENT_PASSWORD));
        assertThat(mvc.post().uri("/api/v1/auth/logout")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)).hasStatus(HttpStatus.NO_CONTENT);

        assertAuthRequired(change(accessToken, CURRENT_PASSWORD, NEW_PASSWORD));
        assertAuthRequired(change(null, CURRENT_PASSWORD, NEW_PASSWORD));

        assertThat(login(CURRENT_PASSWORD)).hasStatus(HttpStatus.OK);
    }

    @Test
    @DisplayName("UT-BE-AUTH-118 같은 현재 비밀번호로 동시에 두 번 바꾸면 한 번만 성공한다")
    void concurrentChangesSucceedOnce() throws Exception {
        String accessToken = accessToken(login(CURRENT_PASSWORD));
        Callable<Integer> first = () -> change(accessToken, CURRENT_PASSWORD, NEW_PASSWORD + "-1")
                .getResponse().getStatus();
        Callable<Integer> second = () -> change(accessToken, CURRENT_PASSWORD, NEW_PASSWORD + "-2")
                .getResponse().getStatus();

        List<Integer> statuses;
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Integer> firstResult = executor.submit(first);
            Future<Integer> secondResult = executor.submit(second);
            statuses = List.of(firstResult.get(), secondResult.get());
        }

        assertThat(statuses).containsExactlyInAnyOrder(204, 401);
    }

    private void assertValidationFailed(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST).bodyJson().isLenientlyEqualTo("""
                {"error": {"code": "VALIDATION_FAILED"}}
                """);
    }

    private void assertAuthRequired(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED).bodyJson().isLenientlyEqualTo("""
                {"error": {"code": "AUTH_REQUIRED"}}
                """);
    }

    private MvcTestResult change(String accessToken, String currentPassword, String newPassword) {
        return change(accessToken, new PasswordChangeRequest(currentPassword, newPassword, newPassword));
    }

    private MvcTestResult change(String accessToken, PasswordChangeRequest request) {
        var builder = mvc.patch().uri("/api/v1/accounts/me/password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request));
        if (accessToken != null) {
            builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
        }
        return builder.exchange();
    }

    private MvcTestResult login(String password) {
        return mvc.post().uri("/api/v1/auth/login")
                .header(AuthController.CSRF_HEADER, "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest(email, password)))
                .exchange();
    }

    private String accessToken(MvcTestResult loginResult) {
        assertThat(loginResult).hasStatus(HttpStatus.OK);
        return objectMapper.readTree(loginResult.getResponse().getContentAsByteArray())
                .path("data").path("accessToken").asString();
    }

    /** 로그인 때 받은 Refresh Token 쿠키로 갱신한다. */
    private MvcTestResult refresh(MvcTestResult loginResult) {
        Cookie cookie = loginResult.getResponse().getCookie(AuthController.REFRESH_COOKIE_NAME);
        return mvc.post().uri("/api/v1/auth/token/refresh")
                .header(AuthController.CSRF_HEADER, "1")
                .cookie(cookie)
                .exchange();
    }
}
