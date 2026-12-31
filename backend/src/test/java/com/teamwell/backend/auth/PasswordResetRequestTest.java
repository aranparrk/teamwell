package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.teamwell.backend.global.message.MessageSendException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * 비밀번호 재설정 요청(API-AUTH-017) 테스트. 문자는 응답과 따로 나가므로 잠깐 기다리며 확인한다.
 */
class PasswordResetRequestTest extends PasswordResetTestBase {

    private static final int NEVER_SENT_WAIT_MS = 300;

    @Autowired
    private RefreshTokenProvider randomTokenProvider;

    @Test
    @DisplayName("UT-BE-AUTH-077 대상 계정이면 명부 번호로 인증번호를 보내고 증표와 인증번호는 원문을 저장하지 않는다")
    void sendsCodeToRosterPhone() throws Exception {
        Instant before = Instant.now();

        // 대문자와 섞여도 같은 계정으로 찾는다.
        MvcTestResult result = request(email.replace("reset", "Reset"));

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
        JsonNode data = data(result);
        assertThat(Instant.parse(data.path("expiresAt").asString()))
                .isBetween(before.plusSeconds(299), Instant.now().plusSeconds(300));
        assertThat(Instant.parse(data.path("resendAvailableAt").asString()))
                .isBetween(before.plusSeconds(29), Instant.now().plusSeconds(30));

        awaitSent(1);
        String code = lastSentCode();
        await().atMost(Duration.ofMillis(SEND_TIMEOUT_MS))
                .until(() -> rows().getFirst().get("last_sent_at") != null);
        Map<String, Object> row = rows().getFirst();
        assertThat(row.get("purpose")).isEqualTo("PASSWORD_RESET_EMAIL");
        assertThat(row.get("employee_id")).isNull();
        assertThat(row.get("destination")).isEqualTo(phoneNumber);
        assertThat((byte[]) row.get("token_hash"))
                .isEqualTo(randomTokenProvider.hash(data.path("resetToken").asString()));
        assertThat((byte[]) row.get("otp_hmac")).isEqualTo(smsCodeProvider.hash(phoneNumber, code));
        assertThat(result.getResponse().getContentAsString()).doesNotContain(code, phoneNumber);
    }

    @Test
    @DisplayName("UT-BE-AUTH-078 없는 이메일도 같은 모양의 200을 받고 문자는 보내지 않는다")
    void unknownEmailLooksTheSame() throws Exception {
        JsonNode real = data(request(email));
        awaitSent(1);

        MvcTestResult result = request("reset-unknown@teamwell.test");

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode fake = data(result);
        assertThat(fake.propertyNames()).containsExactlyElementsOf(real.propertyNames());
        assertThat(fake.path("message")).isEqualTo(real.path("message"));
        assertThat(fake.path("resetToken").asString()).hasSameSizeAs(real.path("resetToken").asString());
        verify(smsSender, after(NEVER_SENT_WAIT_MS).times(1)).send(any(), any());
    }

    @Test
    @DisplayName("UT-BE-AUTH-079 Google 전용·비활성·퇴사·운영자 계정은 200을 받지만 저장도 발송도 하지 않는다")
    void ineligibleAccountsAreNotSent() {
        jdbcTemplate.update(
                "UPDATE accounts SET password_hash = NULL, google_subject = 'ut-reset-google' WHERE email = ?", email);
        assertThat(request(email)).hasStatus(HttpStatus.OK);

        jdbcTemplate.update("""
                UPDATE accounts SET password_hash = '{argon2}fake', google_subject = NULL, disabled_at = NOW()
                WHERE email = ?
                """, email);
        assertThat(request(email)).hasStatus(HttpStatus.OK);

        jdbcTemplate.update("UPDATE accounts SET disabled_at = NULL WHERE email = ?", email);
        jdbcTemplate.update("UPDATE employees SET ended_at = NOW() WHERE id = ?", employeeId);
        assertThat(request(email)).hasStatus(HttpStatus.OK);

        int before = operatorRowCount();
        assertThat(request("operator@teamwell.test")).hasStatus(HttpStatus.OK);

        verify(smsSender, after(NEVER_SENT_WAIT_MS).never()).send(any(), any());
        assertThat(rows()).isEmpty();
        assertThat(operatorRowCount()).isEqualTo(before);
    }

    @Test
    @DisplayName("UT-BE-AUTH-080 문자를 못 보내도 같은 200을 주고 마지막 발송 시각은 비워 둔다")
    void sendFailureIsNotExposed() {
        doThrow(new MessageSendException("테스트 발송 실패")).when(smsSender).send(any(), any());

        assertThat(request(email)).hasStatus(HttpStatus.OK);

        awaitSent(1);
        assertThat(rows()).singleElement().satisfies(row -> assertThat(row.get("last_sent_at")).isNull());
    }

    @Test
    @DisplayName("UT-BE-AUTH-081 다시 요청하면 이전 재설정은 폐기되고 유효한 것은 한 건만 남는다")
    void newRequestRevokesPrevious() {
        assertThat(request(email)).hasStatus(HttpStatus.OK);
        assertThat(request(email)).hasStatus(HttpStatus.OK);

        awaitSent(2);
        List<Map<String, Object>> rows = rows();
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).get("revoked_at")).isNotNull();
        assertThat(rows.get(1).get("revoked_at")).isNull();
    }

    @Test
    @DisplayName("UT-BE-AUTH-082 같은 이메일로 10분에 5번을 넘기면 있는 이메일과 없는 이메일 모두 429다")
    void tooManyRequestsPerEmail() {
        for (String target : new String[] {email, "reset-limit-unknown@teamwell.test"}) {
            for (int i = 0; i < 5; i++) {
                assertThat(request(target)).hasStatus(HttpStatus.OK);
            }
            assertRateLimited(request(target));
        }
        awaitSent(5);
    }

    @Test
    @DisplayName("UT-BE-AUTH-083 같은 IP에서 이메일을 바꿔 가며 10분에 20번을 넘기면 429다")
    void tooManyRequestsPerIp() {
        for (int i = 0; i < 20; i++) {
            assertThat(request("reset-ip-%d@teamwell.test".formatted(i))).hasStatus(HttpStatus.OK);
        }

        assertRateLimited(request(email));

        verify(smsSender, never()).send(any(), any());
    }

    @Test
    @DisplayName("UT-BE-AUTH-084 이메일이 비거나 형식이 틀리면 400이다")
    void invalidEmailIsValidationFailed() {
        for (String invalid : new String[] {" ", "not-an-email"}) {
            assertThat(request(invalid)).hasStatus(HttpStatus.BAD_REQUEST).bodyJson().isLenientlyEqualTo("""
                    {"error": {"code": "VALIDATION_FAILED"}}
                    """);
        }
    }

    private int operatorRowCount() {
        return jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM auth_verifications v JOIN accounts a ON a.id = v.account_id
                WHERE a.email = 'operator@teamwell.test'
                """, Integer.class);
    }
}
