package com.teamwell.backend.auth;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * 비밀번호 재설정 테스트의 공통 준비. 가짜 임직원에 계정을 붙인다. 문자는 응답과 따로 나가므로 잠깐 기다리며 확인한다.
 */
abstract class PasswordResetTestBase extends SmsVerificationTestBase {

    protected static final int SEND_TIMEOUT_MS = 3000;

    private static final String PATH = "/api/v1/auth/password-resets";

    // 요청 횟수는 이메일·IP별로 서버 메모리에 남는다. 테스트끼리 섞이지 않게 매번 다른 가짜 값을 쓴다.
    private static int sequence = 0;

    protected String email;
    protected String ip;

    @BeforeEach
    void insertAccount() {
        sequence++;
        email = "reset-%d@teamwell.test".formatted(sequence);
        ip = "198.51.100.%d".formatted(sequence);
        jdbcTemplate.update("""
                INSERT INTO accounts (employee_id, email, password_hash, role) VALUES (?, ?, '{argon2}fake', 'EMPLOYEE')
                """, employeeId, email);
    }

    protected MvcTestResult request(String targetEmail) {
        return post("", new PasswordResetRequest(targetEmail));
    }

    protected MvcTestResult resend(String resetToken) {
        return post("/resend", new PasswordResetResendRequest(resetToken));
    }

    protected MvcTestResult complete(String resetToken, String smsCode, String newPassword) {
        return post("/complete", new PasswordResetCompleteRequest(resetToken, smsCode, newPassword, newPassword));
    }

    protected MvcTestResult post(String subPath, Object body) {
        return mvc.post().uri(PATH + subPath)
                .with(httpRequest -> {
                    httpRequest.setRemoteAddr(ip);
                    return httpRequest;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body))
                .exchange();
    }

    protected String requestToken(String targetEmail) throws Exception {
        return data(request(targetEmail)).path("resetToken").asString();
    }

    protected void awaitSent(int count) {
        verify(smsSender, timeout(SEND_TIMEOUT_MS).times(count)).send(eq(phoneNumber), any());
    }

    protected List<Map<String, Object>> rows() {
        return jdbcTemplate.queryForList("""
                SELECT v.* FROM auth_verifications v JOIN accounts a ON a.id = v.account_id
                WHERE a.email = ? ORDER BY v.id
                """, email);
    }
}
