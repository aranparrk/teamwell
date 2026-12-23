package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * 가입 인증번호 확인(API-AUTH-011) 테스트. 테스트마다 인증번호를 한 번 받은 상태에서 시작한다.
 */
class SmsVerificationConfirmTest extends SmsVerificationTestBase {

    private static final String CONFIRM_PATH = "/api/v1/auth/sms-verifications/confirm";

    @Autowired
    private SignupTokenProvider signupTokenProvider;

    private String verificationToken;
    private String code;

    @BeforeEach
    void receiveCode() throws Exception {
        verificationToken = data(send()).path("verificationToken").asString();
        code = lastSentCode();
    }

    @Test
    @DisplayName("UT-BE-AUTH-055 맞는 인증번호면 인증을 끝내고 이 인증에 묶인 30분짜리 가입 증표를 준다")
    void correctCodeIssuesSignupToken() throws Exception {
        Instant before = Instant.now();

        MvcTestResult result = confirm(verificationToken, code);

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode data = data(result);
        assertThat(data.path("registrationType").asString()).isEqualTo("EMPLOYEE");
        assertThat(Instant.parse(data.path("expiresAt").asString()))
                .isBetween(before.plusSeconds(1799), Instant.now().plusSeconds(1800));
        SignupTokenProvider.VerifiedToken token = signupTokenProvider.parse(data.path("signupToken").asString());
        assertThat(token.employeeId()).isEqualTo(employeeId);
        assertThat(token.verificationId()).isEqualTo(verificationRow().get("id"));
        assertThat(verificationRow().get("verified_at")).isNotNull();
        assertThat(verificationRow().get("used_at")).isNull();
    }

    @Test
    @DisplayName("UT-BE-AUTH-056 인증번호가 틀리면 400이고 틀린 횟수가 저장되며, 그 뒤 맞게 입력하면 통과한다")
    void wrongCodeIsCounted() {
        assertThat(confirm(verificationToken, wrongCode())).hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().isLenientlyEqualTo("""
                        {"error": {"code": "VALIDATION_FAILED", "message": "인증번호가 일치하지 않습니다."}}
                        """);
        assertThat(failedAttempts()).isEqualTo(1);

        assertThat(confirm(verificationToken, code)).hasStatus(HttpStatus.OK);
    }

    @Test
    @DisplayName("UT-BE-AUTH-057 5번째로 틀리면 429이고, 그 뒤에는 맞는 번호도 429다")
    void tooManyWrongCodesAreBlocked() {
        for (int i = 0; i < 4; i++) {
            assertThat(confirm(verificationToken, wrongCode())).hasStatus(HttpStatus.BAD_REQUEST);
        }

        assertRateLimited(confirm(verificationToken, wrongCode()));
        assertRateLimited(confirm(verificationToken, code));
        assertThat(failedAttempts()).isEqualTo(5);
    }

    @Test
    @DisplayName("UT-BE-AUTH-058 5분이 지난 인증번호는 맞아도 401이다")
    void expiredCodeIsRejected() {
        jdbcTemplate.update("UPDATE auth_verifications SET expires_at = UTC_TIMESTAMP() WHERE employee_id = ?",
                employeeId);

        assertExpired(confirm(verificationToken, code));
    }

    @Test
    @DisplayName("UT-BE-AUTH-059 재발송하면 이전 증표는 401이고 새 증표와 새 번호만 통과한다")
    void onlyLatestCodeWorksAfterResend() throws Exception {
        moveLastSentBack(30);
        String newToken = data(send()).path("verificationToken").asString();

        assertExpired(confirm(verificationToken, code));
        assertThat(confirm(newToken, lastSentCode())).hasStatus(HttpStatus.OK);
    }

    @Test
    @DisplayName("UT-BE-AUTH-060 이미 끝난 인증으로 다시 확인하면 401이고 가입 증표를 또 주지 않는다")
    void verifiedCodeCannotBeReused() {
        assertThat(confirm(verificationToken, code)).hasStatus(HttpStatus.OK);

        assertExpired(confirm(verificationToken, code));
    }

    @Test
    @DisplayName("UT-BE-AUTH-061 인증번호를 받은 뒤 명부 번호가 바뀌면 맞는 번호도 401이다")
    void changedPhoneIsRejected() {
        jdbcTemplate.update("UPDATE employees SET phone_number = '01000019999' WHERE id = ?", employeeId);

        assertThat(confirm(verificationToken, code)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(verificationRow().get("verified_at")).isNull();
    }

    @Test
    @DisplayName("UT-BE-AUTH-062 인증번호가 숫자 6자리가 아니면 400이고 틀린 횟수로 세지 않는다")
    void malformedCodeIsValidationFailed() {
        for (String malformed : new String[] {null, "", "12345", "1234567", "12a456"}) {
            assertThat(confirm(verificationToken, malformed)).hasStatus(HttpStatus.BAD_REQUEST);
        }

        assertThat(failedAttempts()).isZero();
    }

    private MvcTestResult confirm(String token, String inputCode) {
        return mvc.post().uri(CONFIRM_PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                        new SmsVerificationConfirmRequest(affiliationToken, token, inputCode)))
                .exchange();
    }

    private void assertExpired(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED).bodyJson().isLenientlyEqualTo("""
                {"error": {"code": "AUTH_REQUIRED", "message": "인증 시간이 만료되었습니다. 인증번호를 다시 받아 주세요."}}
                """);
    }

    /** 받은 번호와 반드시 다른 6자리를 만든다. */
    private String wrongCode() {
        return "%06d".formatted((Integer.parseInt(code) + 1) % 1_000_000);
    }

    private int failedAttempts() {
        return ((Number) verificationRow().get("failed_attempts")).intValue();
    }
}
