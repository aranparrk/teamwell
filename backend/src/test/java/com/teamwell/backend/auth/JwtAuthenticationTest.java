package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.teamwell.backend.account.AccountRole;
import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * JWT 인증 필터와 401·403 응답 단위 테스트.
 * 실제 SecurityConfig를 쓰려고 앱 전체를 띄우므로 MySQL이 필요하다(로컬은 docker compose, CI는 서비스 컨테이너).
 * 테스트 전용 컨트롤러로 "로그인 필요" 주소와 "운영자 전용" 주소를 만든다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(JwtAuthenticationTest.TestController.class)
class JwtAuthenticationTest {

    private static final String ISSUER = "teamwell";
    private static final String AUDIENCE = "teamwell-api";
    /** 테스트 키와 다른 가짜 키("another-fake-jwt-secret-key-for-test-only!"의 Base64). 위조 토큰을 만들 때 쓴다. */
    private static final String OTHER_FAKE_SECRET = "YW5vdGhlci1mYWtlLWp3dC1zZWNyZXQta2V5LWZvci10ZXN0LW9ubHkh";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Value("${teamwell.jwt.secret}")
    private String secret;

    @Test
    @DisplayName("UT-BE-AUTH-001 유효한 Bearer 토큰이면 로그인이 필요한 주소를 통과한다")
    void validTokenPasses() {
        String token = jwtTokenProvider.createAccessToken(1L, 10L, AccountRole.EMPLOYEE);

        assertThat(mvc.get().uri("/test/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .hasStatus(HttpStatus.OK)
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"accountId": 1, "sessionId": 10, "role": "EMPLOYEE"}
                        """);
    }

    @Test
    @DisplayName("UT-BE-AUTH-002 로그인 없이 여는 주소는 토큰 없이 통과한다")
    void publicPathPassesWithoutToken() {
        assertThat(mvc.get().uri("/v3/api-docs"))
                .hasStatus(HttpStatus.OK);
    }

    @Test
    @DisplayName("UT-BE-AUTH-003 Authorization 헤더가 없으면 401 AUTH_REQUIRED를 준다")
    void missingTokenReturnsAuthRequired() {
        assertThat(mvc.get().uri("/test/me"))
                .hasStatus(HttpStatus.UNAUTHORIZED)
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"error": {"code": "AUTH_REQUIRED", "message": "로그인이 필요합니다."}}
                        """);
    }

    @Test
    @DisplayName("UT-BE-AUTH-004 임직원 토큰으로 운영자 주소에 오면 403 FORBIDDEN을 준다")
    void employeeTokenOnOpsPathReturnsForbidden() {
        String token = jwtTokenProvider.createAccessToken(1L, 10L, AccountRole.EMPLOYEE);

        assertThat(mvc.get().uri("/api/v1/ops/test").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"error": {"code": "FORBIDDEN", "message": "접근 권한이 없습니다."}}
                        """);
    }

    @Test
    @DisplayName("UT-BE-AUTH-005 만료된 토큰이면 401 AUTH_REQUIRED를 준다")
    void expiredTokenReturnsAuthRequired() {
        // 만료 시간을 -1분으로 만들어 이미 지난 토큰을 만든다.
        JwtTokenProvider expiredProvider = new JwtTokenProvider(secret, ISSUER, AUDIENCE, Duration.ofMinutes(-1));
        String token = expiredProvider.createAccessToken(1L, 10L, AccountRole.EMPLOYEE);

        assertThat(mvc.get().uri("/test/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .hasStatus(HttpStatus.UNAUTHORIZED)
                .bodyJson()
                .extractingPath("$.error.code").isEqualTo("AUTH_REQUIRED");
    }

    @Test
    @DisplayName("UT-BE-AUTH-006 다른 키로 서명했거나 형식이 깨진 토큰이면 401 AUTH_REQUIRED를 준다")
    void forgedOrMalformedTokenReturnsAuthRequired() {
        JwtTokenProvider forgedProvider = new JwtTokenProvider(OTHER_FAKE_SECRET, ISSUER, AUDIENCE, Duration.ofMinutes(15));
        String forgedToken = forgedProvider.createAccessToken(1L, 10L, AccountRole.OPERATOR);

        assertThat(mvc.get().uri("/test/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + forgedToken))
                .hasStatus(HttpStatus.UNAUTHORIZED)
                .bodyJson()
                .extractingPath("$.error.code").isEqualTo("AUTH_REQUIRED");
        assertThat(mvc.get().uri("/test/me").header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt"))
                .hasStatus(HttpStatus.UNAUTHORIZED)
                .bodyJson()
                .extractingPath("$.error.code").isEqualTo("AUTH_REQUIRED");
    }

    @Test
    @DisplayName("운영자 토큰이면 운영자 주소를 통과한다")
    void operatorTokenOnOpsPathPasses() {
        String token = jwtTokenProvider.createAccessToken(2L, 20L, AccountRole.OPERATOR);

        assertThat(mvc.get().uri("/api/v1/ops/test").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .hasStatus(HttpStatus.OK);
    }

    @RestController
    static class TestController {

        @GetMapping("/test/me")
        AuthenticatedAccount me(@AuthenticationPrincipal AuthenticatedAccount account) {
            return account;
        }

        @GetMapping("/api/v1/ops/test")
        String opsOnly() {
            return "ok";
        }
    }
}
