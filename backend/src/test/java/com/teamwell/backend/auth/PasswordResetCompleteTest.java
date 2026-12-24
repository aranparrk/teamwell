package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * 비밀번호 재설정 완료(API-AUTH-019) 테스트.
 */
class PasswordResetCompleteTest extends PasswordResetTestBase {

    private static final String NEW_PASSWORD = "fake-new-password-for-test";

    @Test
    @DisplayName("UT-BE-AUTH-090 인증번호가 맞으면 새 비밀번호로 바뀌고 기존 로그인은 모두 끊긴다")
    void changesPasswordAndRevokesSessions() throws Exception {
        for (int i = 1; i <= 2; i++) {
            jdbcTemplate.update("""
                    INSERT INTO auth_sessions (account_id, token_hash, expires_at)
                    SELECT id, UNHEX(SHA2(CONCAT(email, ?), 256)), NOW() + INTERVAL 8 HOUR FROM accounts WHERE email = ?
                    """, i, email);
        }
        String token = requestToken(email);
        awaitSent(1);

        MvcTestResult result = complete(token, lastSentCode(), NEW_PASSWORD);

        assertThat(result).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM auth_sessions s JOIN accounts a ON a.id = s.account_id
                WHERE a.email = ? AND s.revoked_at IS NULL
                """, Integer.class, email)).isZero();
        assertThat(rows().getFirst().get("used_at")).isNotNull();
        assertThat(login(NEW_PASSWORD)).hasStatus(HttpStatus.OK);
    }

    @Test
    @DisplayName("UT-BE-AUTH-091 로그인이 잠긴 사람도 재설정하면 새 비밀번호로 바로 로그인할 수 있다")
    void unlocksLogin() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(login("fake-wrong-password")).hasStatus(HttpStatus.UNAUTHORIZED);
        }
        assertThat(login("fake-wrong-password")).hasStatus(HttpStatus.TOO_MANY_REQUESTS);
        String token = requestToken(email);
        awaitSent(1);

        assertThat(complete(token, lastSentCode(), NEW_PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(login(NEW_PASSWORD)).hasStatus(HttpStatus.OK);
    }

    @Test
    @DisplayName("UT-BE-AUTH-092 인증번호가 틀리면 400이고 틀린 횟수만 늘고 비밀번호는 그대로다")
    void wrongCodeKeepsPassword() throws Exception {
        String token = requestToken(email);
        awaitSent(1);

        assertWrongCode(complete(token, wrongCode(), NEW_PASSWORD));

        assertThat(((Number) rows().getFirst().get("failed_attempts")).intValue()).isEqualTo(1);
        assertPasswordUnchanged();
    }

    @Test
    @DisplayName("UT-BE-AUTH-093 5번째로 틀리면 진짜 증표와 가짜 증표 모두 429이고, 그 뒤에는 맞는 번호도 막는다")
    void tooManyFailures() throws Exception {
        String realToken = requestToken(email);
        awaitSent(1);
        String wrongCode = wrongCode();
        String fakeToken = requestToken("reset-complete-unknown@teamwell.test");

        for (String token : new String[] {realToken, fakeToken}) {
            for (int i = 0; i < 4; i++) {
                assertWrongCode(complete(token, wrongCode, NEW_PASSWORD));
            }
            assertRateLimited(complete(token, wrongCode, NEW_PASSWORD));
            assertRateLimited(complete(token, lastSentCode(), NEW_PASSWORD));
        }
        assertThat(rows().getFirst().get("revoked_at")).isNotNull();
        assertPasswordUnchanged();
    }

    @Test
    @DisplayName("UT-BE-AUTH-094 만료·폐기된 증표와 이미 쓴 증표는 인증번호가 맞아도 틀린 번호와 같은 400이다")
    void unusableTokenLooksLikeWrongCode() throws Exception {
        String revoked = requestToken(email);
        awaitSent(1);
        String revokedCode = lastSentCode();
        String token = requestToken(email);
        awaitSent(2);
        String code = lastSentCode();
        assertWrongCode(complete(revoked, revokedCode, NEW_PASSWORD));

        Object id = rows().getLast().get("id");
        Object expiresAt = rows().getLast().get("expires_at");
        jdbcTemplate.update("UPDATE auth_verifications SET expires_at = UTC_TIMESTAMP() WHERE id = ?", id);
        assertWrongCode(complete(token, code, NEW_PASSWORD));
        assertPasswordUnchanged();

        jdbcTemplate.update("UPDATE auth_verifications SET expires_at = ? WHERE id = ?", expiresAt, id);
        assertThat(complete(token, code, NEW_PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);
        assertWrongCode(complete(token, code, "fake-another-password-for-test"));
        assertThat(login(NEW_PASSWORD)).hasStatus(HttpStatus.OK);
    }

    @Test
    @DisplayName("UT-BE-AUTH-095 문자를 받은 뒤 퇴사하거나 명부 번호가 바뀌면 400이고 비밀번호는 그대로다")
    void changedRosterIsRejected() throws Exception {
        String token = requestToken(email);
        awaitSent(1);
        String code = lastSentCode();

        jdbcTemplate.update("UPDATE employees SET ended_at = NOW() WHERE id = ?", employeeId);
        assertWrongCode(complete(token, code, NEW_PASSWORD));

        jdbcTemplate.update("UPDATE employees SET ended_at = NULL, phone_number = '01000019998' WHERE id = ?",
                employeeId);
        assertWrongCode(complete(token, code, NEW_PASSWORD));
        assertPasswordUnchanged();
    }

    @Test
    @DisplayName("UT-BE-AUTH-096 같은 인증번호로 동시에 두 번 요청해도 한 번만 성공한다")
    void concurrentRequestsSucceedOnce() throws Exception {
        String token = requestToken(email);
        awaitSent(1);
        String code = lastSentCode();
        Callable<Integer> request = () -> complete(token, code, NEW_PASSWORD).getResponse().getStatus();

        List<Integer> statuses;
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Integer> first = executor.submit(request);
            Future<Integer> second = executor.submit(request);
            statuses = List.of(first.get(), second.get());
        }

        assertThat(statuses).containsExactlyInAnyOrder(204, 400);
    }

    @Test
    @DisplayName("UT-BE-AUTH-097 새 비밀번호가 15자보다 짧거나 확인 값이 다르면 400이고 틀린 횟수로 세지 않는다")
    void invalidPasswordIsValidationFailed() throws Exception {
        String token = requestToken(email);
        awaitSent(1);

        assertThat(complete(token, lastSentCode(), "short-password")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(post("/complete", new PasswordResetCompleteRequest(
                token, lastSentCode(), NEW_PASSWORD, NEW_PASSWORD + "x")))
                .hasStatus(HttpStatus.BAD_REQUEST).bodyJson().isLenientlyEqualTo("""
                        {"error": {"code": "VALIDATION_FAILED", "message": "비밀번호가 서로 다릅니다."}}
                        """);

        assertThat(((Number) rows().getFirst().get("failed_attempts")).intValue()).isZero();
        assertPasswordUnchanged();
    }

    private String wrongCode() {
        return "000000".equals(lastSentCode()) ? "000001" : "000000";
    }

    private void assertWrongCode(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST).bodyJson().isLenientlyEqualTo("""
                {"error": {"code": "VALIDATION_FAILED", "message": "인증번호가 맞지 않거나 만료되었습니다."}}
                """);
    }

    private void assertPasswordUnchanged() {
        assertThat(jdbcTemplate.queryForObject(
                "SELECT password_hash FROM accounts WHERE email = ?", String.class, email)).isEqualTo("{argon2}fake");
    }

    private MvcTestResult login(String password) {
        return mvc.post().uri("/api/v1/auth/login")
                .header(AuthController.CSRF_HEADER, "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest(email, password)))
                .exchange();
    }
}
