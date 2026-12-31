package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * 기존 계정 재소속(API-AUTH-015·016, Google REAFFILIATION) 테스트.
 * 퇴사 처리 기능이 아직 없어서, 퇴사한 상태(소속이 빈 계정)를 DB에 직접 만들어 두고 새 회사의 문자 인증을 마친 뒤 시작한다.
 */
class ReaffiliationTest extends SmsVerificationTestBase {

    private static final String PASSWORD = "fake-password-only-for-test";
    private static final String EMAIL_PATTERN = "ut-reaffiliation%@teamwell.test";
    private static final String SUBJECT = "fake-google-reaffiliation";

    // 비밀번호 실패 횟수는 이메일별로 서버 메모리에 남는다. 테스트끼리 섞이지 않게 매번 다른 이메일을 쓴다.
    private static int emailSequence = 0;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AccountProofTokenProvider accountProofTokenProvider;

    @MockitoBean
    private GoogleOAuthClient googleOAuthClient;

    private GoogleFlowTester google;
    private String email;
    private Long accountId;
    private String signupToken;

    @BeforeEach
    void prepareFormerEmployee() throws Exception {
        deleteFormerAccounts();
        email = "ut-reaffiliation%d@teamwell.test".formatted(emailSequence++);
        jdbcTemplate.update(
                "INSERT INTO accounts (email, password_hash, google_subject, role) VALUES (?, ?, ?, 'EMPLOYEE')",
                email, passwordEncoder.encode(PASSWORD), SUBJECT);
        accountId = jdbcTemplate.queryForObject("SELECT id FROM accounts WHERE email = ?", Long.class, email);

        String verificationToken = data(send()).path("verificationToken").asString();
        signupToken = data(post("/api/v1/auth/sms-verifications/confirm",
                new SmsVerificationConfirmRequest(affiliationToken, verificationToken, lastSentCode())))
                .path("signupToken").asString();

        google = new GoogleFlowTester(mvc, objectMapper, googleOAuthClient);
        google.chooseGoogleAccount(new GoogleIdentity(SUBJECT, email, true));
    }

    @AfterEach
    void deleteFormerAccounts() {
        for (String table : List.of("auth_sessions", "account_term_consents")) {
            jdbcTemplate.update("DELETE FROM " + table
                    + " WHERE account_id IN (SELECT id FROM accounts WHERE email LIKE ?)", EMAIL_PATTERN);
        }
        jdbcTemplate.update("DELETE FROM accounts WHERE email LIKE ?", EMAIL_PATTERN);
    }

    @Test
    @DisplayName("UT-BE-AUTH-153 소속 없는 계정이 비밀번호로 본인 인증하면 증표만 받고 로그인되지는 않는다")
    void identityGivesOnlyProof() throws Exception {
        MvcTestResult result = verifyIdentity(email, PASSWORD);

        assertThat(result).hasStatus(HttpStatus.OK).headers()
                .doesNotContainHeader(HttpHeaders.SET_COOKIE)
                .hasValue(HttpHeaders.CACHE_CONTROL, "no-store");
        assertThat(data(result).size()).isEqualTo(2);
        assertThat(accountProofTokenProvider.parse(data(result).path("accountProofToken").asString()))
                .isEqualTo(accountId);
        assertThat(data(result).path("expiresAt").asString()).isNotBlank();
        assertThat(linkedEmployeeId()).isNull();
    }

    @Test
    @DisplayName("UT-BE-AUTH-154 재소속 본인 인증은 비밀번호가 틀리거나 아직 소속이 있으면 거절한다")
    void wrongPasswordOrAffiliatedAccountIsRejected() {
        assertError(verifyIdentity(email, "wrong-password-for-test"),
                HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");

        jdbcTemplate.update("UPDATE accounts SET employee_id = ? WHERE id = ?", employeeId, accountId);
        assertError(verifyIdentity(email, PASSWORD), HttpStatus.CONFLICT, "INVALID_STATE");
    }

    @Test
    @DisplayName("UT-BE-AUTH-155 재소속 증표로는 다른 API를 쓸 수 없다")
    void proofIsNotAccessToken() {
        assertThat(mvc.get().uri("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + proof()))
                .hasStatus(HttpStatus.UNAUTHORIZED)
                .bodyJson().extractingPath("$.error.code").isEqualTo("AUTH_REQUIRED");
    }

    @Test
    @DisplayName("UT-BE-AUTH-156 새 회사 명부에 연결하면 계정은 그대로이고 다시 로그인해야 한다")
    void connectsExistingAccount() throws Exception {
        jdbcTemplate.update("INSERT INTO auth_sessions (account_id, token_hash, expires_at) VALUES (?, ?, ?)",
                accountId, new byte[32], LocalDateTime.now().plusHours(1).withNano(0));
        Map<String, Object> before = account();

        MvcTestResult result = reaffiliate(signupToken, proof(), null);

        assertThat(result).hasStatus(HttpStatus.OK).headers().doesNotContainHeader(HttpHeaders.SET_COOKIE);
        JsonNode data = data(result);
        assertThat(data.path("accountId").asLong()).isEqualTo(accountId);
        assertThat(data.path("registrationType").asString()).isEqualTo("EMPLOYEE");
        assertThat(data.path("loginRequired").asBoolean()).isTrue();
        assertThat(data.path("login").isNull()).isTrue();

        Map<String, Object> after = account();
        for (String column : List.of("id", "email", "password_hash", "google_subject")) {
            assertThat(after.get(column)).as(column).isEqualTo(before.get(column));
        }
        assertThat(after.get("employee_id")).isEqualTo(employeeId);
        assertThat(verificationRow().get("used_at")).isNotNull();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM auth_sessions WHERE account_id = ? AND revoked_at IS NULL",
                Integer.class, accountId)).isZero();
        assertThat(data(post("/api/v1/auth/login", new LoginRequest(email, PASSWORD))).path("employeeId").asLong())
                .isEqualTo(employeeId);
    }

    @Test
    @DisplayName("UT-BE-AUTH-157 이미 다른 계정에 연결된 명부에는 연결할 수 없다")
    void linkedEmployeeIsRejected() {
        jdbcTemplate.update("INSERT INTO accounts (employee_id, email, password_hash, role) "
                + "VALUES (?, 'ut-reaffiliation-other@teamwell.test', 'fake-hash', 'EMPLOYEE')", employeeId);

        assertError(reaffiliate(signupToken, proof(), null), HttpStatus.CONFLICT, "DUPLICATE_RESOURCE");
        assertNothingChanged();
    }

    @Test
    @DisplayName("UT-BE-AUTH-158 없는 이메일도 같은 401이고, 비밀번호를 5번 틀리면 로그인과 함께 잠긴다")
    void repeatedFailuresAreLocked() {
        assertError(verifyIdentity("ut-reaffiliation-none@teamwell.test", PASSWORD),
                HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
        for (int i = 0; i < 4; i++) {
            assertError(verifyIdentity(email, "wrong-password-for-test"),
                    HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");
        }
        assertRateLimited(verifyIdentity(email, "wrong-password-for-test"));
        assertRateLimited(verifyIdentity(email, PASSWORD));
        assertRateLimited(post("/api/v1/auth/login", new LoginRequest(email, PASSWORD)));
    }

    @Test
    @DisplayName("UT-BE-AUTH-159 비활성 계정과 운영자 계정은 본인 인증이 403이다")
    void disabledAndOperatorAccountsAreRejected() {
        jdbcTemplate.update("UPDATE accounts SET disabled_at = NOW() WHERE id = ?", accountId);
        assertError(verifyIdentity(email, PASSWORD), HttpStatus.FORBIDDEN, "FORBIDDEN");

        jdbcTemplate.update("UPDATE accounts SET role = 'OPERATOR', disabled_at = NULL WHERE id = ?", accountId);
        assertError(verifyIdentity(email, PASSWORD), HttpStatus.FORBIDDEN, "FORBIDDEN");
    }

    @Test
    @DisplayName("UT-BE-AUTH-160 증표가 가짜이거나 서로 바뀌면 401이고 소속은 그대로다")
    void fakeOrSwappedTokensAreRejected() {
        assertError(reaffiliate("fake-token", proof(), null), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");
        assertError(reaffiliate(signupToken, "fake-token", null), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");
        assertError(reaffiliate(proof(), signupToken, null), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");
        assertError(reaffiliate(signupToken, accountProofTokenProvider.createToken(Long.MAX_VALUE).token(), null),
                HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");
        assertThat(linkedEmployeeId()).isNull();
    }

    @Test
    @DisplayName("UT-BE-AUTH-161 임직원이 명부 정보를 함께 보내면 400이고 소속과 문자 인증은 그대로다")
    void employeeCannotSendProfile() {
        assertError(reaffiliate(signupToken, proof(), Map.of("department", "다른부서")),
                HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertNothingChanged();
    }

    @Test
    @DisplayName("UT-BE-AUTH-162 소속 확인 뒤 새 회사에서 퇴사 처리됐으면 409이고 연결하지 않는다")
    void endedEmployeeIsRejected() {
        jdbcTemplate.update("UPDATE employees SET ended_at = NOW() WHERE id = ?", employeeId);

        assertError(reaffiliate(signupToken, proof(), null), HttpStatus.CONFLICT, "INVALID_STATE");
        assertNothingChanged();
    }

    @Test
    @DisplayName("UT-BE-AUTH-163 본인 확인 뒤 다른 회사에 먼저 연결된 계정이면 409이고 먼저 연결된 소속이 유지된다")
    void accountConnectedElsewhereIsRejected() {
        String proof = proof();
        jdbcTemplate.update("INSERT INTO employees (company_id, employee_no, name) "
                + "SELECT id, 'UT-REAFF-0001', '테스트다른소속' FROM companies WHERE company_code = 'TW-0000-TEST'");
        try {
            jdbcTemplate.update("UPDATE accounts SET employee_id = "
                    + "(SELECT id FROM employees WHERE employee_no = 'UT-REAFF-0001') WHERE id = ?", accountId);

            assertError(reaffiliate(signupToken, proof, null), HttpStatus.CONFLICT, "INVALID_STATE");
            assertThat(linkedEmployeeId()).isNotNull().isNotEqualTo(employeeId);
            assertThat(verificationRow().get("used_at")).isNull();
        } finally {
            jdbcTemplate.update("UPDATE accounts SET employee_id = NULL WHERE id = ?", accountId);
            jdbcTemplate.update("DELETE FROM employees WHERE employee_no = 'UT-REAFF-0001'");
        }
    }

    @Test
    @DisplayName("UT-BE-AUTH-164 같은 증표로 동시에 두 번 요청하면 한 번만 연결된다")
    void concurrentRequestsConnectOnce() throws Exception {
        String proof = proof();
        Callable<Integer> request = () -> reaffiliate(signupToken, proof, null).getResponse().getStatus();
        List<Integer> statuses;
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Integer> first = executor.submit(request);
            Future<Integer> second = executor.submit(request);
            statuses = List.of(first.get(), second.get());
        }

        assertThat(statuses).containsExactlyInAnyOrder(200, 401);
        assertThat(linkedEmployeeId()).isEqualTo(employeeId);
    }

    @Test
    @DisplayName("UT-BE-AUTH-165 연결된 Google로 본인 확인을 하면 로그인 없이 증표를 받고, 그 증표로 재소속된다")
    void verifiesWithGoogle() {
        MvcTestResult exchanged = google.run(null, googleStartBody());

        JsonNode data = google.data(exchanged);
        assertThat(data.path("status").asString()).isEqualTo("REAFFILIATION_VERIFIED");
        assertThat(data.path("signupToken").asString()).isEqualTo(signupToken);
        assertThat(data.path("googleProofToken").isNull()).isTrue();
        assertThat(exchanged.getResponse().getCookie(AuthController.REFRESH_COOKIE_NAME)).isNull();
        assertThat(reaffiliate(signupToken, data.path("accountProofToken").asString(), null))
                .hasStatus(HttpStatus.OK);
        assertThat(linkedEmployeeId()).isEqualTo(employeeId);
    }

    @Test
    @DisplayName("UT-BE-AUTH-166 Google 본인 확인을 취소하면 가입 증표만 돌려주고, 연결 안 된 Google은 401, 이전 소속이 남았으면 409다")
    void googleFailuresAreRejected() {
        JsonNode cancelled = google.data(google.exchange(
                google.returnFromGoogle(google.start(null, googleStartBody()), "error=access_denied")));
        assertThat(cancelled.path("status").asString()).isEqualTo("CANCELLED");
        assertThat(cancelled.path("purpose").asString()).isEqualTo("REAFFILIATION");
        assertThat(cancelled.path("signupToken").asString()).isEqualTo(signupToken);
        assertThat(cancelled.path("accountProofToken").isNull()).isTrue();

        google.chooseGoogleAccount(new GoogleIdentity("fake-google-unknown", email, true));
        assertError(google.run(null, googleStartBody()), HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS");

        google.chooseGoogleAccount(new GoogleIdentity(SUBJECT, email, true));
        jdbcTemplate.update("UPDATE accounts SET employee_id = ? WHERE id = ?", employeeId, accountId);
        assertError(google.run(null, googleStartBody()), HttpStatus.CONFLICT, "INVALID_STATE");
    }

    private Map<String, Object> googleStartBody() {
        return Map.of("purpose", "REAFFILIATION", "signupToken", signupToken);
    }

    private MvcTestResult verifyIdentity(String loginEmail, String password) {
        return post("/api/v1/auth/reaffiliations/identity", new ReaffiliationIdentityRequest(loginEmail, password));
    }

    private String proof() {
        return accountProofTokenProvider.createToken(accountId).token();
    }

    private MvcTestResult reaffiliate(String token, String proof, Map<String, Object> profile) {
        Map<String, Object> body = new HashMap<>(Map.of("signupToken", token, "accountProofToken", proof));
        body.put("profile", profile);
        return post("/api/v1/auth/reaffiliations", body);
    }

    private MvcTestResult post(String path, Object body) {
        return mvc.post().uri(path)
                .header(AuthController.CSRF_HEADER, "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body))
                .exchange();
    }

    private void assertError(MvcTestResult result, HttpStatus status, String code) {
        assertThat(result).hasStatus(status).bodyJson().extractingPath("$.error.code").isEqualTo(code);
    }

    private void assertNothingChanged() {
        assertThat(linkedEmployeeId()).isNull();
        assertThat(verificationRow().get("used_at")).isNull();
    }

    private Map<String, Object> account() {
        return jdbcTemplate.queryForMap("SELECT * FROM accounts WHERE id = ?", accountId);
    }

    private Long linkedEmployeeId() {
        return (Long) account().get("employee_id");
    }
}
