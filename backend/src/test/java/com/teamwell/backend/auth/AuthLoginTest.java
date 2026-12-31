package com.teamwell.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.LocalDateTime;

import com.teamwell.backend.account.AccountRole;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 일반 로그인(API-AUTH-001) 테스트. local 시드 계정(비밀번호 teamwell-local-pass, 모두 가짜 값)을 쓴다.
 * 앱 전체를 띄우고 Flyway 시드를 쓰므로 MySQL이 필요하다.
 * 클래스 전체에 @Transactional을 붙여 테스트가 만든 세션·상태 변경을 끝나면 되돌린다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class AuthLoginTest {

    private static final String SEED_PASSWORD = "teamwell-local-pass";
    private static final String LOGIN_PATH = "/api/v1/auth/login";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private RefreshTokenProvider refreshTokenProvider;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("UT-BE-AUTH-007 네 역할 모두 이메일·비밀번호로 로그인하면 역할과 소속을 받는다")
    void loginSucceedsForEachRole() throws Exception {
        assertLoginData("operator@teamwell.test", AccountRole.OPERATOR, false);
        assertLoginData("hr@teamwell.test", AccountRole.COMPANY_ADMIN, true);
        assertLoginData("health@teamwell.test", AccountRole.HEALTH_MANAGER, true);
        // 대문자가 섞여도 같은 계정으로 찾는다(DB에는 소문자로 저장).
        assertLoginData("Employee1@TeamWell.test", AccountRole.EMPLOYEE, true);
    }

    @Test
    @DisplayName("UT-BE-AUTH-008 로그인하면 Refresh Token을 HttpOnly 쿠키로 주고 DB에는 해시와 8시간 만료만 저장한다")
    void loginIssuesRefreshCookieAndSession() {
        MockHttpServletResponse response = login("employee1@teamwell.test", SEED_PASSWORD, true).getResponse();

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
        String setCookie = response.getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookie)
                .startsWith(AuthController.REFRESH_COOKIE_NAME + "=")
                .contains("HttpOnly", "SameSite=Strict", "Path=/api/v1/auth", "Max-Age=");

        // 쿠키 값(원문)을 해시하면 DB의 세션 행을 찾을 수 있어야 한다. 원문은 DB에 없다.
        String refreshToken = setCookie.substring(setCookie.indexOf('=') + 1, setCookie.indexOf(';'));
        LocalDateTime expiresAt = jdbcTemplate.queryForObject(
                "SELECT expires_at FROM auth_sessions WHERE token_hash = ? AND revoked_at IS NULL",
                LocalDateTime.class, refreshTokenProvider.hash(refreshToken));
        // DB의 DATETIME은 초 아래를 반올림해 저장하므로 앞뒤 1분 여유를 둔다.
        assertThat(Duration.between(LocalDateTime.now(), expiresAt))
                .isBetween(Duration.ofHours(8).minusMinutes(1), Duration.ofHours(8).plusMinutes(1));
    }

    @Test
    @DisplayName("UT-BE-AUTH-009 틀린 비밀번호와 없는 이메일은 같은 401 INVALID_CREDENTIALS를 주고 쿠키를 주지 않는다")
    void wrongPasswordAndUnknownEmailLookTheSame() {
        String expected = """
                {"error": {"code": "INVALID_CREDENTIALS", "message": "이메일 또는 비밀번호를 확인해 주세요. (1/5)"}}
                """;
        MvcTestResult wrongPassword = login("employee1@teamwell.test", "fake-wrong-password", true);
        MvcTestResult unknownEmail = login("nobody@teamwell.test", SEED_PASSWORD, true);

        for (MvcTestResult result : new MvcTestResult[] {wrongPassword, unknownEmail}) {
            assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED).bodyJson().isEqualTo(expected);
            assertThat(result.getResponse().getHeader(HttpHeaders.SET_COOKIE)).isNull();
        }
    }

    @Test
    @DisplayName("UT-BE-AUTH-010 퇴사로 소속이 끝난 임직원은 비밀번호가 맞아도 403이고 세션을 만들지 않는다")
    void endedEmployeeCannotLogin() {
        jdbcTemplate.update("UPDATE employees SET ended_at = NOW() WHERE work_email = ?", "employee2@teamwell.test");
        int before = sessionCount("employee2@teamwell.test");

        MvcTestResult result = login("employee2@teamwell.test", SEED_PASSWORD, true);

        assertThat(result).hasStatus(HttpStatus.FORBIDDEN).bodyJson().isLenientlyEqualTo("""
                {"error": {"code": "FORBIDDEN"}}
                """);
        assertThat(result.getResponse().getHeader(HttpHeaders.SET_COOKIE)).isNull();
        assertThat(sessionCount("employee2@teamwell.test")).isEqualTo(before);
    }

    @Test
    @DisplayName("UT-BE-AUTH-011 비활성 계정은 비밀번호가 맞아도 403이다")
    void disabledAccountCannotLogin() {
        jdbcTemplate.update("UPDATE accounts SET disabled_at = NOW() WHERE email = ?", "health@teamwell.test");
        int before = sessionCount("health@teamwell.test");

        assertThat(login("health@teamwell.test", SEED_PASSWORD, true))
                .hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"error": {"code": "FORBIDDEN"}}
                        """);
        assertThat(sessionCount("health@teamwell.test")).isEqualTo(before);
    }

    @Test
    @DisplayName("UT-BE-AUTH-012 X-CSRF-Protection 헤더가 없으면 403이고 로그인하지 않는다")
    void missingCsrfHeaderIsRejected() {
        int before = sessionCount("employee1@teamwell.test");
        MvcTestResult result = login("employee1@teamwell.test", SEED_PASSWORD, false);

        assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(sessionCount("employee1@teamwell.test")).isEqualTo(before);
    }

    @Test
    @DisplayName("UT-BE-AUTH-013 이메일 형식이 틀리거나 비밀번호가 비면 400 VALIDATION_FAILED와 칸별 오류를 준다")
    void invalidInputReturnsFieldErrors() {
        assertThat(login("not-an-email", "", true))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"error": {"code": "VALIDATION_FAILED"}}
                        """);
        JsonNode fieldErrors = readJson(login("not-an-email", "", true)).path("error").path("fieldErrors");
        assertThat(fieldErrors.findValuesAsString("field")).containsExactlyInAnyOrder("email", "password");
    }

    @Test
    @DisplayName("UT-BE-AUTH-076 있는 이메일과 없는 이메일 모두 틀린 횟수를 똑같이 알려 주고, 5번째 실패부터는 맞는 비밀번호여도 429를 준다")
    void locksExistingAndUnknownEmailTheSameWay() {
        // 잠금은 메모리에 남아 되돌려지지 않으므로, 다른 테스트가 쓰는 시드 이메일 대신 이 테스트만의 이메일로 바꿔 쓴다.
        String existing = "lock-existing@teamwell.test";
        String unknown = "lock-unknown@teamwell.test";
        jdbcTemplate.update("UPDATE accounts SET email = ? WHERE email = ?", existing, "employee2@teamwell.test");

        for (String email : new String[] {existing, unknown}) {
            for (int i = 1; i < 5; i++) {
                assertThat(login(email, "fake-wrong-password", true)).hasStatus(HttpStatus.UNAUTHORIZED)
                        .bodyJson().extractingPath("$.error.message")
                        .isEqualTo("이메일 또는 비밀번호를 확인해 주세요. (%d/5)".formatted(i));
            }
            for (String password : new String[] {"fake-wrong-password", SEED_PASSWORD}) {
                assertThat(login(email, password, true)).hasStatus(HttpStatus.TOO_MANY_REQUESTS)
                        .bodyJson().isLenientlyEqualTo("""
                                {"error": {"code": "RATE_LIMITED",
                                           "message": "%s"}}
                                """.formatted("로그인에 5번 실패해 10분 동안 로그인할 수 없습니다. "
                                        + "비밀번호를 잊었다면 비밀번호 재설정을 이용해 주세요."));
            }
        }
    }

    private MvcTestResult login(String email, String password, boolean withCsrfHeader) {
        var request = mvc.post().uri(LOGIN_PATH)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest(email, password)));
        if (withCsrfHeader) {
            request = request.header("X-CSRF-Protection", "1");
        }
        return request.exchange();
    }

    private void assertLoginData(String email, AccountRole role, boolean hasAffiliation) throws Exception {
        MvcTestResult result = login(email, SEED_PASSWORD, true);
        assertThat(result).hasStatus(HttpStatus.OK);

        JsonNode data = readJson(result).path("data");
        assertThat(data.path("role").asString()).isEqualTo(role.name());
        assertThat(data.path("tokenType").asString()).isEqualTo("Bearer");
        assertThat(data.path("companyId").isNull()).isEqualTo(!hasAffiliation);
        assertThat(data.path("employeeId").isNull()).isEqualTo(!hasAffiliation);

        // Access Token 안의 계정·역할이 응답과 같고, 방금 만든 세션 ID(sid)가 들어 있다.
        Claims claims = jwtTokenProvider.parse(data.path("accessToken").asString());
        assertThat(claims.getSubject()).isEqualTo(String.valueOf(data.path("accountId").asLong()));
        assertThat(claims.get(JwtTokenProvider.ROLE_CLAIM, String.class)).isEqualTo(role.name());
        assertThat(claims.get(JwtTokenProvider.SESSION_ID_CLAIM, Long.class)).isNotNull();
    }

    private JsonNode readJson(MvcTestResult result) {
        return objectMapper.readTree(result.getResponse().getContentAsByteArray());
    }

    /** 그 계정의 세션 수. 같은 DB를 쓰는 로컬 앱에서 직접 로그인한 세션도 섞이므로, 테스트는 0이 아니라 전후를 비교한다. */
    private int sessionCount(String email) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM auth_sessions s JOIN accounts a ON a.id = s.account_id WHERE a.email = ?",
                Integer.class, email);
    }
}
