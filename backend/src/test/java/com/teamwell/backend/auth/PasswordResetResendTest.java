package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;

/**
 * 비밀번호 재설정 인증번호 재발송(API-AUTH-018) 테스트.
 * 30초를 기다리지 않으려고 재발송 간격을 0초로 둔다. 간격은 PasswordResetLimiterTest가 확인한다.
 */
@TestPropertySource(properties = "teamwell.auth.sms-resend-interval=0s")
class PasswordResetResendTest extends PasswordResetTestBase {

    @Test
    @DisplayName("UT-BE-AUTH-087 다시 보내면 인증번호만 바뀌고 증표·만료 시각·틀린 횟수는 그대로다")
    void resendChangesOnlyCode() throws Exception {
        String token = requestToken(email);
        awaitSent(1);
        jdbcTemplate.update("UPDATE auth_verifications SET failed_attempts = 3 WHERE id = ?", rows().getFirst().get("id"));
        Map<String, Object> before = rows().getFirst();

        assertThat(resend(token)).hasStatus(HttpStatus.OK);

        awaitSent(2);
        assertThat(rows()).hasSize(1);
        Map<String, Object> row = rows().getFirst();
        assertThat((byte[]) row.get("otp_hmac")).isEqualTo(smsCodeProvider.hash(phoneNumber, lastSentCode()));
        assertThat((byte[]) row.get("token_hash")).isEqualTo((byte[]) before.get("token_hash"));
        assertThat(row.get("expires_at")).isEqualTo(before.get("expires_at"));
        assertThat(row.get("failed_attempts")).isEqualTo(before.get("failed_attempts"));
    }

    @Test
    @DisplayName("UT-BE-AUTH-088 가짜·만료 증표도 같은 모양의 200을 받고 문자는 보내지 않는다")
    void invalidTokenLooksTheSame() throws Exception {
        String token = requestToken(email);
        JsonNode real = data(resend(token));
        awaitSent(2);

        JsonNode fake = data(resend(requestToken("reset-resend-unknown@teamwell.test")));
        jdbcTemplate.update("UPDATE auth_verifications SET expires_at = UTC_TIMESTAMP() WHERE id = ?",
                rows().getFirst().get("id"));
        JsonNode expired = data(resend(token));

        for (JsonNode invalid : new JsonNode[] {fake, expired}) {
            assertThat(invalid.propertyNames()).containsExactlyElementsOf(real.propertyNames());
            assertThat(invalid.path("message")).isEqualTo(real.path("message"));
        }
        verify(smsSender, after(300).times(2)).send(any(), any());
    }

    @Test
    @DisplayName("UT-BE-AUTH-089 한 증표로 5번 보내면 다음은 진짜 증표와 가짜 증표 모두 429다")
    void tooManyResends() throws Exception {
        for (String target : new String[] {email, "reset-resend-limit@teamwell.test"}) {
            String token = requestToken(target);
            for (int i = 0; i < 4; i++) {
                assertThat(resend(token)).hasStatus(HttpStatus.OK);
            }
            assertRateLimited(resend(token));
        }
    }
}
