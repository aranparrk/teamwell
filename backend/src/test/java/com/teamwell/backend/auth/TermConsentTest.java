package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 약관 동의 현황 조회(API-AUTH-021)와 재동의(API-AUTH-022) 테스트. 동의 기록이 없는 가짜 운영자 계정으로 로그인한다.
 * 동시 요청을 보려면 요청마다 실제로 저장되어야 해서 @Transactional을 쓰지 않고, 만든 계정을 직접 지운다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class TermConsentTest {

    private static final String PATH = "/api/v1/accounts/me/term-consents";
    private static final String EMAIL = "term-consent@teamwell.test";
    private static final String PASSWORD = "fake-password-only-for-test";
    private static final String OLD_VERSION = "v0.0";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TermCatalog termCatalog;

    private Long accountId;
    private String accessToken;
    private List<RegistrationRequest.TermConsent> allConsents;

    @BeforeEach
    void login() {
        deleteAccount();   // 지난 실행이 중간에 멈춰 남은 계정이 있으면 지운다
        jdbcTemplate.update("INSERT INTO accounts (email, password_hash, role) VALUES (?, ?, 'OPERATOR')",
                EMAIL, passwordEncoder.encode(PASSWORD));
        accountId = jdbcTemplate.queryForObject("SELECT id FROM accounts WHERE email = ?", Long.class, EMAIL);
        accessToken = data(mvc.post().uri("/api/v1/auth/login")
                .header(AuthController.CSRF_HEADER, "1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest(EMAIL, PASSWORD)))
                .exchange()).path("accessToken").asString();
        allConsents = termCatalog.getTerms().stream()
                .map(term -> new RegistrationRequest.TermConsent(term.code(), term.version()))
                .toList();
    }

    @AfterEach
    void deleteAccount() {
        for (String table : new String[] {"auth_sessions", "account_term_consents"}) {
            jdbcTemplate.update("DELETE FROM " + table
                    + " WHERE account_id IN (SELECT id FROM accounts WHERE email = ?)", EMAIL);
        }
        jdbcTemplate.update("DELETE FROM accounts WHERE email = ?", EMAIL);
    }

    @Test
    @DisplayName("UT-BE-AUTH-145 이전 버전에만 동의했으면 현황이 미동의이고 다시 동의해야 한다고 나온다")
    void oldVersionIsNotAgreed() {
        insertOldConsents();

        MvcTestResult result = status(accessToken);

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode data = data(result);
        assertThat(data.path("allRequiredAgreed").asBoolean()).isFalse();
        assertThat(data.path("items").size()).isEqualTo(allConsents.size());
        for (JsonNode item : data.path("items")) {
            assertThat(item.path("title").asString()).isNotBlank();
            assertThat(item.path("termVersion").asString()).isNotEqualTo(OLD_VERSION);
            assertThat(item.path("agreed").asBoolean()).isFalse();
            assertThat(item.path("agreedAt").isNull()).isTrue();
        }
    }

    @Test
    @DisplayName("UT-BE-AUTH-146 재동의하면 201이고 버전·시각이 저장되며 이전 버전 기록도 남는다")
    void agreesToCurrentTerms() {
        insertOldConsents();

        MvcTestResult result = agree(accessToken, allConsents);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        JsonNode items = data(result).path("items");
        assertThat(items.size()).isEqualTo(allConsents.size());
        assertThat(items.get(0).path("agreedAt").asString()).endsWith("Z");
        assertThat(consentCount()).isEqualTo(allConsents.size() * 2);

        JsonNode status = data(status(accessToken));
        assertThat(status.path("allRequiredAgreed").asBoolean()).isTrue();
        assertThat(status.path("items").get(0).path("agreedAt").asString())
                .isEqualTo(items.get(0).path("agreedAt").asString());
    }

    @Test
    @DisplayName("UT-BE-AUTH-147 필수 약관 중 일부만 동의하면 그것만 저장되고 아직 다시 동의해야 한다고 나온다")
    void partialConsentIsStored() {
        assertThat(agree(accessToken, allConsents.subList(0, 1))).hasStatus(HttpStatus.CREATED);

        JsonNode status = data(status(accessToken));
        assertThat(status.path("allRequiredAgreed").asBoolean()).isFalse();
        assertThat(status.path("items").get(0).path("agreed").asBoolean()).isTrue();
        assertThat(status.path("items").get(1).path("agreed").asBoolean()).isFalse();
    }

    @Test
    @DisplayName("UT-BE-AUTH-148 이미 동의한 약관에 다시 동의해도 처음 동의한 시각이 그대로다")
    void repeatedConsentKeepsFirstTime() {
        assertThat(agree(accessToken, allConsents)).hasStatus(HttpStatus.CREATED);
        jdbcTemplate.update("UPDATE account_term_consents SET agreed_at = '2026-01-02 03:04:05' WHERE account_id = ?",
                accountId);

        MvcTestResult second = agree(accessToken, allConsents);

        assertThat(second).hasStatus(HttpStatus.CREATED);
        for (JsonNode item : data(second).path("items")) {
            assertThat(item.path("agreedAt").asString()).isEqualTo("2026-01-02T03:04:05Z");
        }
        assertThat(consentCount()).isEqualTo(allConsents.size());
    }

    @Test
    @DisplayName("UT-BE-AUTH-149 동의 버튼을 동시에 두 번 눌러도 둘 다 201이고 기록은 한 번만 남는다")
    void concurrentConsentsAreStoredOnce() throws Exception {
        Callable<Integer> request = () -> agree(accessToken, allConsents).getResponse().getStatus();

        List<Integer> statuses;
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Integer> first = executor.submit(request);
            Future<Integer> second = executor.submit(request);
            statuses = List.of(first.get(), second.get());
        }

        assertThat(statuses).containsExactly(201, 201);
        assertThat(consentCount()).isEqualTo(allConsents.size());
    }

    @Test
    @DisplayName("UT-BE-AUTH-150 지금 버전이 아닌 약관이 섞이면 409 CONSENT_VERSION_MISMATCH이고 아무것도 저장되지 않는다")
    void oldVersionIsRejected() {
        List<RegistrationRequest.TermConsent> consents = List.of(allConsents.get(0),
                new RegistrationRequest.TermConsent(allConsents.get(1).termCode(), OLD_VERSION));

        assertError(agree(accessToken, consents), HttpStatus.CONFLICT, "CONSENT_VERSION_MISMATCH");
        assertThat(consentCount()).isZero();
    }

    @Test
    @DisplayName("UT-BE-AUTH-151 빈 목록·없는 약관·같은 약관 중복이면 400이고 저장되지 않는다")
    void invalidConsentsAreRejected() {
        RegistrationRequest.TermConsent first = allConsents.getFirst();
        List<List<RegistrationRequest.TermConsent>> invalidConsents = List.of(
                List.of(),
                List.of(first, new RegistrationRequest.TermConsent("UNKNOWN_TERM", "v1")),
                List.of(first, first));

        for (List<RegistrationRequest.TermConsent> consents : invalidConsents) {
            assertError(agree(accessToken, consents), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        }
        assertThat(consentCount()).isZero();
    }

    @Test
    @DisplayName("UT-BE-AUTH-152 토큰이 없거나 이미 로그아웃한 세션이면 조회와 재동의 모두 401이다")
    void requiresActiveSession() {
        assertError(status(null), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");
        assertError(agree(null, allConsents), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");

        assertThat(mvc.post().uri("/api/v1/auth/logout")
                .header(AuthController.CSRF_HEADER, "1")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)).hasStatus(HttpStatus.NO_CONTENT);

        assertError(status(accessToken), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");
        assertError(agree(accessToken, allConsents), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");
        assertThat(consentCount()).isZero();
    }

    private void insertOldConsents() {
        for (RegistrationRequest.TermConsent consent : allConsents) {
            jdbcTemplate.update("""
                    INSERT INTO account_term_consents (account_id, term_code, term_version, agreed_at)
                    VALUES (?, ?, ?, '2026-01-01 00:00:00')
                    """, accountId, consent.termCode(), OLD_VERSION);
        }
    }

    private MvcTestResult status(String token) {
        var builder = mvc.get().uri(PATH);
        if (token != null) {
            builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return builder.exchange();
    }

    private MvcTestResult agree(String token, List<RegistrationRequest.TermConsent> consents) {
        var builder = mvc.post().uri(PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new TermConsentRequest(consents)));
        if (token != null) {
            builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return builder.exchange();
    }

    private JsonNode data(MvcTestResult result) {
        return objectMapper.readTree(result.getResponse().getContentAsByteArray()).path("data");
    }

    private void assertError(MvcTestResult result, HttpStatus status, String code) {
        assertThat(result).hasStatus(status).bodyJson().extractingPath("$.error.code").isEqualTo(code);
    }

    private int consentCount() {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM account_term_consents WHERE account_id = ?", Integer.class, accountId);
    }
}
