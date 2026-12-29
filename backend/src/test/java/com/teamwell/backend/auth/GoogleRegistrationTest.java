package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * 임직원 Google 회원가입(API-AUTH-014) 테스트. 테스트마다 문자 인증을 마친 상태에서 시작한다.
 */
class GoogleRegistrationTest extends SmsVerificationTestBase {

    private static final String SUBJECT = "fake-google-signup";
    private static final String EMAIL = "ut-google-signup@teamwell.test";
    private static final GoogleIdentity GOOGLE = new GoogleIdentity(SUBJECT, "UT-Google-Signup@teamwell.test", true);

    @Autowired
    private TermCatalog termCatalog;

    @Autowired
    private GoogleProofTokenProvider googleProofTokenProvider;

    @MockitoBean
    private GoogleOAuthClient googleOAuthClient;

    private GoogleFlowTester google;
    private String signupToken;
    private List<RegistrationRequest.TermConsent> consents;

    @BeforeEach
    void verifyPhone() throws Exception {
        String verificationToken = data(send()).path("verificationToken").asString();
        signupToken = data(post("/api/v1/auth/sms-verifications/confirm",
                new SmsVerificationConfirmRequest(affiliationToken, verificationToken, lastSentCode())))
                .path("signupToken").asString();
        consents = termCatalog.getTerms().stream()
                .map(term -> new RegistrationRequest.TermConsent(term.code(), term.version()))
                .toList();
        google = new GoogleFlowTester(mvc, objectMapper, googleOAuthClient);
        google.chooseGoogleAccount(GOOGLE);
    }

    @Test
    @DisplayName("UT-BE-AUTH-137 Google 인증 결과로 가입하면 비밀번호 없는 계정과 약관 동의가 저장되고 Google로 로그인된다")
    void registersWithGoogle() {
        JsonNode exchanged = google.data(google.run(null, startBody()));
        assertThat(exchanged.path("status").asString()).isEqualTo("SIGNUP_VERIFIED");
        assertThat(exchanged.path("registrationType").asString()).isEqualTo("EMPLOYEE");
        assertThat(exchanged.path("consents").size()).isEqualTo(3);
        assertThat(accountCount()).isZero();

        assertThat(register(exchanged.path("signupToken").asString(),
                exchanged.path("googleProofToken").asString(), consents)).hasStatus(HttpStatus.CREATED);

        Map<String, Object> account = jdbcTemplate.queryForMap(
                "SELECT * FROM accounts WHERE employee_id = ?", employeeId);
        assertThat(account.get("email")).isEqualTo(EMAIL);
        assertThat(account.get("google_subject")).isEqualTo(SUBJECT);
        assertThat(account.get("password_hash")).isNull();
        assertThat(account.get("email_verified_at")).isNotNull();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM account_term_consents WHERE account_id = ?",
                Integer.class, account.get("id"))).isEqualTo(3);
        assertThat(google.data(google.run(null, Map.of("purpose", "LOGIN"))).path("status").asString())
                .isEqualTo("AUTHENTICATED");
    }

    @Test
    @DisplayName("UT-BE-AUTH-138 Google에서 취소해도 가입 증표와 동의한 약관을 돌려받아 이어서 가입할 수 있다")
    void cancelKeepsSignupDraft() {
        JsonNode exchanged = google.data(google.exchange(
                google.returnFromGoogle(google.start(null, startBody()), "error=access_denied")));

        assertThat(exchanged.path("status").asString()).isEqualTo("CANCELLED");
        assertThat(exchanged.path("signupToken").asString()).isEqualTo(signupToken);
        assertThat(exchanged.path("consents").size()).isEqualTo(3);
        assertThat(exchanged.path("googleProofToken").isNull()).isTrue();
    }

    @Test
    @DisplayName("UT-BE-AUTH-139 가입 증표가 가짜면 Google 인증을 시작할 수 없다")
    void fakeSignupTokenCannotStart() {
        assertError(google.start(null, Map.of("purpose", "SIGNUP", "signupToken", "fake-token")),
                HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");
        assertError(google.start(null, Map.of("purpose", "SIGNUP")), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");
    }

    @Test
    @DisplayName("UT-BE-AUTH-140 Google 증표가 가짜이거나 다른 가입 증표로 받은 것이면 401이고 가입되지 않는다")
    void foreignProofIsRejected() {
        assertError(register(signupToken, "fake-proof", consents), HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");
        assertError(register(signupToken, googleProofTokenProvider.createToken(GOOGLE, "other-signup-token"), consents),
                HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED");
        assertThat(accountCount()).isZero();
    }

    @Test
    @DisplayName("UT-BE-AUTH-141 이미 쓰는 이메일이거나 이미 연결된 Google이면 409이고 가입되지 않는다")
    void duplicateGoogleIsRejected() {
        assertError(register(new GoogleIdentity(SUBJECT, "employee1@teamwell.test", true)),
                HttpStatus.CONFLICT, "DUPLICATE_RESOURCE");

        jdbcTemplate.update("UPDATE accounts SET google_subject = ? WHERE email = 'employee1@teamwell.test'", SUBJECT);
        try {
            assertError(register(GOOGLE), HttpStatus.CONFLICT, "DUPLICATE_RESOURCE");
        } finally {
            jdbcTemplate.update("UPDATE accounts SET google_subject = NULL WHERE email = 'employee1@teamwell.test'");
        }
        assertThat(accountCount()).isZero();
    }

    @Test
    @DisplayName("UT-BE-AUTH-142 Google이 이메일을 확인하지 않은 계정이면 409이고 가입되지 않는다")
    void unverifiedEmailIsRejected() {
        assertError(register(new GoogleIdentity(SUBJECT, EMAIL, false)), HttpStatus.CONFLICT, "INVALID_STATE");
        assertError(register(new GoogleIdentity(SUBJECT, null, false)), HttpStatus.CONFLICT, "INVALID_STATE");
        assertThat(accountCount()).isZero();
    }

    @Test
    @DisplayName("UT-BE-AUTH-143 Google로 가입해도 필수 약관이 빠지면 400이고 가입되지 않는다")
    void missingConsentIsRejected() {
        String proof = googleProofTokenProvider.createToken(GOOGLE, signupToken);

        assertError(register(signupToken, proof, List.of()), HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertError(register(signupToken, proof, consents.subList(0, 2)),
                HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        assertThat(accountCount()).isZero();
    }

    private Map<String, Object> startBody() {
        return Map.of("purpose", "SIGNUP", "signupToken", signupToken, "consents", consents);
    }

    private MvcTestResult register(GoogleIdentity identity) {
        return register(signupToken, googleProofTokenProvider.createToken(identity, signupToken), consents);
    }

    private MvcTestResult register(String token, String proof, List<RegistrationRequest.TermConsent> agreed) {
        return post("/api/v1/auth/registrations/google", new GoogleRegistrationRequest(token, proof, agreed, null));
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

    private int accountCount() {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM accounts WHERE employee_id = ?", Integer.class, employeeId);
    }
}
