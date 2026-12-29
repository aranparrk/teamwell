package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * 가입 약관 조회(API-AUTH-012)와 회원가입(API-AUTH-013) 테스트. 테스트마다 문자 인증을 마친 상태에서 시작한다.
 */
class RegistrationTest extends SmsVerificationTestBase {

    private static final String EMAIL = "ut-signup@teamwell.test";
    private static final String PASSWORD = "fake-password-only-for-test";

    @Autowired
    private TermCatalog termCatalog;

    private String signupToken;
    private List<RegistrationRequest.TermConsent> allConsents;

    @BeforeEach
    void verifyPhone() throws Exception {
        String verificationToken = data(send()).path("verificationToken").asString();
        signupToken = data(post("/api/v1/auth/sms-verifications/confirm",
                new SmsVerificationConfirmRequest(affiliationToken, verificationToken, lastSentCode())))
                .path("signupToken").asString();
        allConsents = termCatalog.getTerms().stream()
                .map(term -> new RegistrationRequest.TermConsent(term.code(), term.version()))
                .toList();
    }

    @Test
    @DisplayName("UT-BE-AUTH-063 로그인 없이 필수 약관 3개의 버전과 본문을 조회한다")
    void termsArePublic() throws Exception {
        MvcTestResult result = mvc.get().uri("/api/v1/auth/terms").exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode items = data(result).path("items");
        assertThat(items.size()).isEqualTo(3);
        for (JsonNode item : items) {
            assertThat(item.path("termCode").asString()).isNotBlank();
            assertThat(item.path("termVersion").asString()).isNotBlank();
            assertThat(item.path("content").asString()).isNotBlank();
            assertThat(item.path("required").asBoolean()).isTrue();
        }
    }

    @Test
    @DisplayName("UT-BE-AUTH-064 가입하면 임직원 계정과 약관 동의가 저장되고 그 이메일로 로그인할 수 있다")
    void registersEmployee() throws Exception {
        MvcTestResult result = register(request("UT-Signup@TeamWell.test", PASSWORD, PASSWORD, allConsents));

        assertThat(result).hasStatus(HttpStatus.CREATED);
        JsonNode data = data(result);
        assertThat(data.path("role").asString()).isEqualTo("EMPLOYEE");
        assertThat(data.path("loginRequired").asBoolean()).isTrue();

        Map<String, Object> account = jdbcTemplate.queryForMap(
                "SELECT * FROM accounts WHERE employee_id = ?", employeeId);
        assertThat(account.get("id")).isEqualTo(data.path("accountId").asLong());
        assertThat(account.get("email")).isEqualTo(EMAIL);
        assertThat(account.get("email_verified_at")).isNull();
        assertThat((String) account.get("password_hash")).startsWith("{argon2}").doesNotContain(PASSWORD);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM account_term_consents WHERE account_id = ?",
                Integer.class, account.get("id"))).isEqualTo(3);
        assertThat(verificationRow().get("used_at")).isNotNull();

        assertThat(post("/api/v1/auth/login", new LoginRequest(EMAIL, PASSWORD))).hasStatus(HttpStatus.OK);
    }

    @Test
    @DisplayName("UT-BE-AUTH-065 가입 증표가 가짜이거나 이미 가입에 썼으면 401이다")
    void invalidOrUsedTokenIsRejected() {
        assertError(register(new RegistrationRequest("fake-token", EMAIL, PASSWORD, PASSWORD, allConsents, null)),
                HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");
        assertThat(accountCount()).isZero();

        assertThat(register(validRequest())).hasStatus(HttpStatus.CREATED);
        assertError(register(request("ut-signup2@teamwell.test", PASSWORD, PASSWORD, allConsents)),
                HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");
        assertThat(accountCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-AUTH-066 이미 쓰는 이메일이면 409이고, 다른 이메일로 바꾸면 같은 증표로 가입된다")
    void duplicateEmailIsRejected() {
        assertError(register(request("Employee1@teamwell.test", PASSWORD, PASSWORD, allConsents)),
                HttpStatus.CONFLICT, "DUPLICATE_RESOURCE");
        assertThat(accountCount()).isZero();

        assertThat(register(validRequest())).hasStatus(HttpStatus.CREATED);
    }

    @Test
    @DisplayName("UT-BE-AUTH-067 필수 약관이 빠지거나 없는 약관·중복 동의가 있으면 400이다")
    void invalidConsentsAreRejected() {
        RegistrationRequest.TermConsent first = allConsents.getFirst();
        List<List<RegistrationRequest.TermConsent>> invalidConsents = List.of(
                List.of(),
                allConsents.subList(0, 2),
                List.of(first, first, allConsents.get(1), allConsents.get(2)),
                List.of(first, allConsents.get(1), allConsents.get(2),
                        new RegistrationRequest.TermConsent("UNKNOWN_TERM", "v1")));

        for (List<RegistrationRequest.TermConsent> consents : invalidConsents) {
            assertError(register(request(EMAIL, PASSWORD, PASSWORD, consents)),
                    HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        }
        assertThat(accountCount()).isZero();
    }

    @Test
    @DisplayName("UT-BE-AUTH-068 동의한 약관 버전이 지금 버전과 다르면 409다")
    void changedTermsAreRejected() {
        List<RegistrationRequest.TermConsent> oldConsents = allConsents.stream()
                .map(consent -> new RegistrationRequest.TermConsent(consent.termCode(), "v0.0"))
                .toList();

        assertError(register(request(EMAIL, PASSWORD, PASSWORD, oldConsents)),
                HttpStatus.CONFLICT, "INVALID_STATE");
        assertThat(accountCount()).isZero();
    }

    @Test
    @DisplayName("UT-BE-AUTH-069 비밀번호가 15자보다 짧거나 128자보다 길거나 확인 값과 다르면 400이다")
    void invalidPasswordIsRejected() {
        String tooShort = "a".repeat(14);
        String tooLong = "a".repeat(129);

        assertError(register(request(EMAIL, tooShort, tooShort, allConsents)),
                HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertError(register(request(EMAIL, tooLong, tooLong, allConsents)),
                HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertError(register(request(EMAIL, PASSWORD, PASSWORD + "x", allConsents)),
                HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertThat(accountCount()).isZero();
    }

    @Test
    @DisplayName("UT-BE-AUTH-070 문자 인증 뒤 명부 번호가 바뀌면 401, 퇴사하면 409이고 가입되지 않는다")
    void changedRosterIsRejected() {
        jdbcTemplate.update("UPDATE employees SET phone_number = '01000019999' WHERE id = ?", employeeId);
        assertError(register(validRequest()), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");

        jdbcTemplate.update("UPDATE employees SET phone_number = ?, ended_at = NOW() WHERE id = ?",
                phoneNumber, employeeId);
        assertError(register(validRequest()), HttpStatus.CONFLICT, "INVALID_STATE");
        assertThat(accountCount()).isZero();
    }

    @Test
    @DisplayName("UT-BE-AUTH-071 가입 버튼을 동시에 두 번 눌러도 계정은 하나만 만들어진다")
    void concurrentRegistrationCreatesOneAccount() throws Exception {
        Callable<Integer> request = () -> register(validRequest()).getResponse().getStatus();

        List<Integer> statuses;
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Integer> first = executor.submit(request);
            Future<Integer> second = executor.submit(request);
            statuses = List.of(first.get(), second.get());
        }

        assertThat(statuses).containsExactlyInAnyOrder(201, 401);
        assertThat(accountCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-AUTH-072 X-CSRF-Protection 헤더가 없으면 403이고 가입되지 않는다")
    void missingCsrfHeaderIsRejected() {
        MvcTestResult result = mvc.post().uri("/api/v1/auth/registrations")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(validRequest()))
                .exchange();

        assertError(result, HttpStatus.FORBIDDEN, "FORBIDDEN");
        assertThat(accountCount()).isZero();
    }

    private RegistrationRequest validRequest() {
        return request(EMAIL, PASSWORD, PASSWORD, allConsents);
    }

    private RegistrationRequest request(String email, String password, String confirmation,
            List<RegistrationRequest.TermConsent> consents) {
        return new RegistrationRequest(signupToken, email, password, confirmation, consents, null);
    }

    private MvcTestResult register(RegistrationRequest request) {
        return post("/api/v1/auth/registrations", request);
    }

    private MvcTestResult post(String path, Object body) {
        return mvc.post().uri(path)
                .header("X-CSRF-Protection", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body))
                .exchange();
    }

    private void assertError(MvcTestResult result, HttpStatus status, String code) {
        assertThat(result).hasStatus(status).bodyJson().extractingPath("$.error.code").isEqualTo(code);
    }

    private int accountCount() {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM accounts WHERE employee_id = ?", Integer.class, employeeId);
    }
}
