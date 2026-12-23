package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.teamwell.backend.global.message.MessageSendException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;

/**
 * 가입 인증번호 발송·재발송(API-AUTH-010) 테스트.
 */
class SmsVerificationSendTest extends SmsVerificationTestBase {

    @Test
    @DisplayName("UT-BE-AUTH-045 맞는 소속 확인 증표면 명부 번호로 인증번호를 보내고 원문은 저장하지 않는다")
    void sendsCodeToRosterPhone() throws Exception {
        Instant before = Instant.now();

        MvcTestResult result = send();

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode data = data(result);
        assertThat(Instant.parse(data.path("expiresAt").asString()))
                .isBetween(before.plusSeconds(299), Instant.now().plusSeconds(300));
        assertThat(Instant.parse(data.path("resendAvailableAt").asString()))
                .isBetween(before.plusSeconds(29), Instant.now().plusSeconds(30));
        assertThat(data.path("remainingAttempts").asInt()).isEqualTo(5);

        String code = lastSentCode();
        Map<String, Object> row = verificationRow();
        assertThat(row.get("destination")).isEqualTo(phoneNumber);
        assertThat((byte[]) row.get("otp_hmac")).isEqualTo(smsCodeProvider.hash(phoneNumber, code));
        assertThat(result.getResponse().getContentAsString()).doesNotContain(code, phoneNumber);
    }

    @Test
    @DisplayName("UT-BE-AUTH-046 증표가 가짜면 401이고 문자를 보내지 않는다")
    void invalidTokenIsRejected() {
        assertThat(send("fake-token")).hasStatus(HttpStatus.UNAUTHORIZED);

        verify(smsSender, never()).send(any(), any());
    }

    @Test
    @DisplayName("UT-BE-AUTH-047 증표를 받은 뒤 번호가 바뀌거나 퇴사하면 401이고 문자를 보내지 않는다")
    void changedRosterIsRejected() {
        jdbcTemplate.update("UPDATE employees SET phone_number = '01000019999' WHERE id = ?", employeeId);
        assertThat(send()).hasStatus(HttpStatus.UNAUTHORIZED);

        jdbcTemplate.update("UPDATE employees SET phone_number = ?, ended_at = NOW() WHERE id = ?",
                phoneNumber, employeeId);
        assertThat(send()).hasStatus(HttpStatus.UNAUTHORIZED);

        verify(smsSender, never()).send(any(), any());
    }

    @Test
    @DisplayName("UT-BE-AUTH-048 보낸 지 30초가 안 지나면 다시 요청해도 429다")
    void resendTooSoonIsRateLimited() {
        assertThat(send()).hasStatus(HttpStatus.OK);

        assertRateLimited(send());

        verify(smsSender, times(1)).send(any(), any());
    }

    @Test
    @DisplayName("UT-BE-AUTH-049 30초 뒤 재발송하면 인증번호와 증표만 바뀌고 만료 시각과 틀린 횟수는 그대로다")
    void resendKeepsExpiryAndFailures() throws Exception {
        JsonNode first = data(send());
        moveLastSentBack(30);
        jdbcTemplate.update("UPDATE auth_verifications SET failed_attempts = 3 WHERE employee_id = ?", employeeId);

        MvcTestResult result = send();

        assertThat(result).hasStatus(HttpStatus.OK);
        JsonNode second = data(result);
        assertThat(second.path("verificationToken").asString())
                .isNotEqualTo(first.path("verificationToken").asString());
        assertThat(second.path("expiresAt").asString()).isEqualTo(first.path("expiresAt").asString());
        assertThat(second.path("remainingAttempts").asInt()).isEqualTo(2);
        // 한 건만 남아야 하므로 queryForMap이 한 행이 아니면 실패한다.
        assertThat((byte[]) verificationRow().get("otp_hmac"))
                .isEqualTo(smsCodeProvider.hash(phoneNumber, lastSentCode()));
    }

    @Test
    @DisplayName("UT-BE-AUTH-050 인증번호를 5번 틀렸으면 만료될 때까지 재발송도 429이고, 만료되면 새로 시작한다")
    void tooManyFailuresBlockResendUntilExpiry() throws Exception {
        assertThat(send()).hasStatus(HttpStatus.OK);
        moveLastSentBack(30);
        jdbcTemplate.update("UPDATE auth_verifications SET failed_attempts = 5 WHERE employee_id = ?", employeeId);
        assertRateLimited(send());

        jdbcTemplate.update("UPDATE auth_verifications SET expires_at = UTC_TIMESTAMP() WHERE employee_id = ?",
                employeeId);

        MvcTestResult restarted = send();
        assertThat(restarted).hasStatus(HttpStatus.OK);
        assertThat(data(restarted).path("remainingAttempts").asInt()).isEqualTo(5);
    }

    @Test
    @DisplayName("UT-BE-AUTH-051 문자를 못 보내면 503이고 저장하지 않아서 바로 다시 요청할 수 있다")
    void sendFailureIsRolledBack() {
        doThrow(new MessageSendException("테스트 발송 실패")).when(smsSender).send(any(), any());

        assertThat(send()).hasStatus(HttpStatus.SERVICE_UNAVAILABLE).bodyJson().isLenientlyEqualTo("""
                {"error": {"code": "SERVICE_UNAVAILABLE", "message": "인증번호를 발송하지 못했습니다."}}
                """);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM auth_verifications WHERE employee_id = ?", Integer.class, employeeId)).isZero();

        doNothing().when(smsSender).send(any(), any());
        assertThat(send()).hasStatus(HttpStatus.OK);
    }

    @Test
    @DisplayName("UT-BE-AUTH-052 같은 번호로 10분 안에 5번 보냈으면 여섯 번째는 429다")
    void tooManySendsAreRateLimited() {
        for (int i = 0; i < 5; i++) {
            assertThat(send()).hasStatus(HttpStatus.OK);
            moveLastSentBack(30);
        }

        assertRateLimited(send());

        verify(smsSender, times(5)).send(any(), any());
    }

    @Test
    @DisplayName("UT-BE-AUTH-053 같은 사람이 동시에 두 번 요청해도 문자는 한 번만 간다")
    void concurrentRequestsSendOnce() throws Exception {
        Callable<Integer> request = () -> send().getResponse().getStatus();

        List<Integer> statuses;
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<Integer> first = executor.submit(request);
            Future<Integer> second = executor.submit(request);
            statuses = List.of(first.get(), second.get());
        }

        assertThat(statuses).containsExactlyInAnyOrder(200, 429);
        verify(smsSender, times(1)).send(any(), any());
    }

    @Test
    @DisplayName("UT-BE-AUTH-054 소속 확인 증표가 비면 400이다")
    void blankTokenIsValidationFailed() {
        assertThat(send(" ")).hasStatus(HttpStatus.BAD_REQUEST).bodyJson().isLenientlyEqualTo("""
                {"error": {"code": "VALIDATION_FAILED"}}
                """);
    }
}
