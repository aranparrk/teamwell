package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.teamwell.backend.ops.InvitationTokenProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 최초 인사 담당자 가입(API-AUTH-013) 테스트. 테스트마다 유효한 초대 링크를 확인한 상태에서 시작한다.
 * 실패했을 때 저장이 되돌려지는지 보려고 @Transactional을 붙이지 않고, 넣은 데이터를 직접 지운다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class FirstCompanyAdminRegistrationTest {

    private static final String BUSINESS_NO = "0000000098";
    private static final String EMAIL = "ut-first-admin@teamwell.test";
    private static final String PASSWORD = "fake-password-only-for-test";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private InvitationTokenProvider invitationTokenProvider;

    @Autowired
    private TermCatalog termCatalog;

    @Autowired
    private GoogleProofTokenProvider googleProofTokenProvider;

    @Autowired
    private AccountProofTokenProvider accountProofTokenProvider;

    private Long companyId;
    private Long employeeId;
    private String signupToken;

    @BeforeEach
    void setUp() throws Exception {
        deleteTestData();
        jdbcTemplate.update("INSERT INTO companies (name, business_registration_no) VALUES ('초대기업(가짜)', ?)",
                BUSINESS_NO);
        companyId = jdbcTemplate.queryForObject(
                "SELECT id FROM companies WHERE business_registration_no = ?", Long.class, BUSINESS_NO);
        jdbcTemplate.update("INSERT INTO employees (company_id, employee_no, name) VALUES (?, 'UT-ADMIN', '테스트담당')",
                companyId);
        employeeId = jdbcTemplate.queryForObject(
                "SELECT id FROM employees WHERE company_id = ?", Long.class, companyId);
        String invitationToken = invitationTokenProvider.generateToken();
        jdbcTemplate.update("""
                INSERT INTO company_invitations (employee_id, invited_by_account_id, email, token_hash, expires_at)
                SELECT ?, id, 'ut-invited@teamwell.test', ?, ? FROM accounts WHERE email = 'operator@teamwell.test'
                """, employeeId, invitationTokenProvider.hashToken(invitationToken),
                LocalDateTime.now(ZoneOffset.UTC).plusMinutes(30).withNano(0));
        signupToken = data(post("/api/v1/auth/invitations/verify", new InvitationVerifyRequest(invitationToken)))
                .path("signupToken").asString();
    }

    @AfterEach
    void deleteTestData() {
        String accountIds = "(SELECT a.id FROM accounts a JOIN employees e ON e.id = a.employee_id "
                + "JOIN companies c ON c.id = e.company_id WHERE c.business_registration_no = ?)";
        String employeeIds = "(SELECT e.id FROM employees e "
                + "JOIN companies c ON c.id = e.company_id WHERE c.business_registration_no = ?)";
        jdbcTemplate.update("DELETE FROM auth_sessions WHERE account_id IN " + accountIds, BUSINESS_NO);
        jdbcTemplate.update("DELETE FROM account_term_consents WHERE account_id IN " + accountIds, BUSINESS_NO);
        jdbcTemplate.update("DELETE FROM company_invitations WHERE employee_id IN " + employeeIds, BUSINESS_NO);
        jdbcTemplate.update("DELETE FROM accounts WHERE employee_id IN " + employeeIds, BUSINESS_NO);
        jdbcTemplate.update("""
                DELETE e FROM employees e JOIN companies c ON c.id = e.company_id
                WHERE c.business_registration_no = ?
                """, BUSINESS_NO);
        jdbcTemplate.update("DELETE FROM companies WHERE business_registration_no = ?", BUSINESS_NO);
    }

    @Test
    @DisplayName("UT-BE-AUTH-103 초대받은 담당자가 가입하면 인사 담당자 계정과 기업코드가 생기고 로그인되며, 같은 증표로 다시 가입하면 401이다")
    void registersFirstCompanyAdmin() throws Exception {
        MvcTestResult result = register(body());

        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(data(result).path("role").asString()).isEqualTo("COMPANY_ADMIN");
        assertThat(data(result).path("registrationType").asString()).isEqualTo("FIRST_COMPANY_ADMIN");
        Map<String, Object> employee = jdbcTemplate.queryForMap("SELECT * FROM employees WHERE id = ?", employeeId);
        assertThat(employee.get("phone_number")).isEqualTo("01000000098");
        assertThat(employee.get("department")).isEqualTo("인사팀");
        assertThat(companyCode()).matches("TW-[0-9A-Z]{4}-[0-9A-Z]{4}");
        assertThat(usedInvitationCount()).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM account_term_consents t JOIN accounts a ON a.id = t.account_id
                WHERE a.employee_id = ?
                """, Integer.class, employeeId)).isEqualTo(3);
        assertThat(post("/api/v1/auth/login", new LoginRequest(EMAIL, PASSWORD))).hasStatus(HttpStatus.OK);

        assertRejected(register(body()), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED", 1);
    }

    @Test
    @DisplayName("UT-BE-AUTH-104 명부 정보가 없거나 형식이 틀리면 400이고 아무것도 저장하지 않는다")
    void missingOrInvalidProfileIsRejected() {
        Map<String, Object> withoutProfile = body();
        withoutProfile.remove("profile");
        assertRejected(register(withoutProfile), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", 0);

        for (Map.Entry<String, Object> invalid : Map.<String, Object>of(
                "phoneNumber", "123", "gender", "OTHER", "department", "  ", "workEmail", "not-email",
                "birthDate", "2999-01-01").entrySet()) {
            Map<String, Object> request = body();
            profile(request).put(invalid.getKey(), invalid.getValue());
            assertRejected(register(request), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", 0);
        }
        assertNothingSaved();
    }

    @Test
    @DisplayName("UT-BE-AUTH-105 명부에 이미 있는 값은 가입할 때 보낸 값으로 바꾸지 않는다")
    void existingProfileIsKept() {
        jdbcTemplate.update("UPDATE employees SET department = '원래부서' WHERE id = ?", employeeId);

        assertThat(register(body())).hasStatus(HttpStatus.CREATED);
        assertThat(jdbcTemplate.queryForObject("SELECT department FROM employees WHERE id = ?",
                String.class, employeeId)).isEqualTo("원래부서");
    }

    @Test
    @DisplayName("UT-BE-AUTH-106 링크 확인 뒤 초대가 만료되거나 취소되면 가입은 401이다")
    void expiredOrRevokedInvitationIsRejected() {
        jdbcTemplate.update("UPDATE company_invitations SET expires_at = '2020-01-01' WHERE employee_id = ?",
                employeeId);
        assertRejected(register(body()), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED", 0);

        jdbcTemplate.update("""
                UPDATE company_invitations SET expires_at = '2999-01-01', revoked_at = NOW() WHERE employee_id = ?
                """, employeeId);
        assertRejected(register(body()), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED", 0);
        assertNothingSaved();
    }

    @Test
    @DisplayName("UT-BE-AUTH-107 이미 쓰는 이메일이면 409이고 모두 되돌리며, 다른 이메일로는 가입된다")
    void duplicateEmailRollsBack() {
        Map<String, Object> request = body();
        request.put("email", "employee1@teamwell.test");

        assertRejected(register(request), HttpStatus.CONFLICT, "DUPLICATE_RESOURCE", 0);
        assertNothingSaved();
        assertThat(register(body())).hasStatus(HttpStatus.CREATED);
    }

    @Test
    @DisplayName("UT-BE-AUTH-108 기업코드를 발급하지 못하면 409이고 계정과 명부 정보도 저장하지 않는다")
    void codeIssueFailureRollsBack() {
        // 더 나중 초대가 다른 사람에게 가 있으면 최초 담당자가 아니라서 기업코드 발급이 거절된다.
        jdbcTemplate.update("INSERT INTO employees (company_id, employee_no, name) VALUES (?, 'UT-OTHER', '테스트다른')",
                companyId);
        jdbcTemplate.update("""
                INSERT INTO company_invitations (employee_id, invited_by_account_id, email, token_hash, expires_at)
                SELECT e.id, a.id, 'ut-other@teamwell.test', ?, '2999-01-01' FROM employees e, accounts a
                WHERE e.employee_no = 'UT-OTHER' AND a.email = 'operator@teamwell.test'
                """, invitationTokenProvider.hashToken(invitationTokenProvider.generateToken()));

        assertRejected(register(body()), HttpStatus.CONFLICT, "INVALID_STATE", 0);
        assertNothingSaved();
    }

    @Test
    @DisplayName("UT-BE-AUTH-109 같은 초대로 동시에 가입하면 계정은 하나만 생긴다")
    void concurrentRegistrationCreatesOneAccount() throws Exception {
        Callable<Integer> request = () -> register(body()).getResponse().getStatus();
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
    @DisplayName("UT-BE-AUTH-144 초대받은 담당자가 Google로 가입하면 비밀번호 없는 인사 담당자 계정과 기업코드가 생긴다")
    void registersFirstCompanyAdminWithGoogle() {
        Map<String, Object> request = body();
        request.keySet().removeAll(List.of("email", "password", "passwordConfirmation"));
        request.put("googleProofToken", googleProofTokenProvider.createToken(
                new GoogleIdentity("fake-google-first-admin", EMAIL, true), signupToken));

        assertThat(post("/api/v1/auth/registrations/google", request)).hasStatus(HttpStatus.CREATED);

        Map<String, Object> account = jdbcTemplate.queryForMap(
                "SELECT * FROM accounts WHERE employee_id = ?", employeeId);
        assertThat(account.get("role")).isEqualTo("COMPANY_ADMIN");
        assertThat(account.get("google_subject")).isEqualTo("fake-google-first-admin");
        assertThat(account.get("password_hash")).isNull();
        assertThat(companyCode()).matches("TW-[0-9A-Z]{4}-[0-9A-Z]{4}");
        assertThat(usedInvitationCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("UT-BE-AUTH-167 초대받은 담당자가 쓰던 계정을 연결하면 인사 담당자로 바뀌고 기업코드가 생기며 바로 로그인된다")
    void reaffiliatesFirstCompanyAdmin() throws Exception {
        jdbcTemplate.update("INSERT INTO accounts (email, password_hash, role) VALUES (?, 'fake-hash', 'EMPLOYEE')",
                EMAIL);
        Long accountId = jdbcTemplate.queryForObject("SELECT id FROM accounts WHERE email = ?", Long.class, EMAIL);
        try {
            Map<String, Object> request = new LinkedHashMap<>(Map.of("signupToken", signupToken,
                    "accountProofToken", accountProofTokenProvider.createToken(accountId).token()));
            assertThat(post("/api/v1/auth/reaffiliations", request)).hasStatus(HttpStatus.BAD_REQUEST);
            assertNothingSaved();

            request.put("profile", body().get("profile"));
            MvcTestResult result = post("/api/v1/auth/reaffiliations", request);

            assertThat(result).hasStatus(HttpStatus.OK);
            assertThat(result.getResponse().getCookie(AuthController.REFRESH_COOKIE_NAME)).isNotNull();
            assertThat(data(result).path("accountId").asLong()).isEqualTo(accountId);
            assertThat(data(result).path("loginRequired").asBoolean()).isFalse();
            assertThat(data(result).path("login").path("role").asString()).isEqualTo("COMPANY_ADMIN");
            assertThat(data(result).path("login").path("companyId").asLong()).isEqualTo(companyId);
            assertThat(companyCode()).matches("TW-[0-9A-Z]{4}-[0-9A-Z]{4}");
            assertThat(usedInvitationCount()).isEqualTo(1);
        } finally {
            // 연결에 실패하면 소속이 비어 공통 정리에서 지워지지 않으므로 직접 지운다.
            jdbcTemplate.update("DELETE FROM accounts WHERE id = ? AND employee_id IS NULL", accountId);
        }
    }

    private Map<String, Object> body() {
        Map<String, Object> profile = new LinkedHashMap<>(Map.of(
                "phoneNumber", "010-0000-0098", "birthDate", "1990-01-01", "gender", "FEMALE",
                "department", " 인사팀 ", "jobTitle", "매니저", "workEmail", "ut-admin@teamwell.test",
                "joinedOn", "2020-01-01"));
        List<RegistrationRequest.TermConsent> consents = termCatalog.getTerms().stream()
                .map(term -> new RegistrationRequest.TermConsent(term.code(), term.version()))
                .toList();
        return new LinkedHashMap<>(Map.of(
                "signupToken", signupToken, "email", EMAIL, "password", PASSWORD,
                "passwordConfirmation", PASSWORD, "consents", consents, "profile", profile));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> profile(Map<String, Object> body) {
        return (Map<String, Object>) body.get("profile");
    }

    private MvcTestResult register(Object body) {
        return post("/api/v1/auth/registrations", body);
    }

    private MvcTestResult post(String path, Object body) {
        return mvc.post().uri(path)
                .header("X-CSRF-Protection", "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body))
                .exchange();
    }

    private JsonNode data(MvcTestResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private void assertRejected(MvcTestResult result, HttpStatus status, String code, int accounts) {
        assertThat(result).hasStatus(status).bodyJson().extractingPath("$.error.code").isEqualTo(code);
        assertThat(accountCount()).isEqualTo(accounts);
    }

    private void assertNothingSaved() {
        assertThat(accountCount()).isZero();
        assertThat(companyCode()).isNull();
        assertThat(usedInvitationCount()).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT phone_number FROM employees WHERE id = ?",
                String.class, employeeId)).isNull();
    }

    private int accountCount() {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM accounts WHERE employee_id = ?", Integer.class, employeeId);
    }

    private String companyCode() {
        return jdbcTemplate.queryForObject("SELECT company_code FROM companies WHERE id = ?", String.class, companyId);
    }

    private int usedInvitationCount() {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM company_invitations WHERE employee_id = ? AND used_at IS NOT NULL
                """, Integer.class, employeeId);
    }
}
